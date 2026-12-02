package online.trilha.api.proposta;

import online.trilha.api.comprador.Comprador;
import online.trilha.api.comprador.CompradorRepository;
import online.trilha.api.condicao.CalculadoraDeCondicao;
import online.trilha.api.condicao.Condicao;
import online.trilha.api.condicao.DivisaoComissao;
import online.trilha.api.conta.ContaRepository;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.negocio.NegocioRepository;
import online.trilha.api.opcaopagamento.OpcaoPagamento;
import online.trilha.api.opcaopagamento.OpcoesQueValem;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.parceiro.ParceiroRepository;
import online.trilha.api.simulador.SimuladorService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

import static online.trilha.api.infra.validacao.Documentos.digitos;

/**
 * A Trilha abre uma negociação — o iniciarNegociacao do painel. É o caminho do
 * simulador encurtado: a proposta nasce com os números congelados do dia e é
 * ACEITA na mesma transação, pelo mesmo aceite de sempre (DecisaoPropostaService),
 * que tira a unidade do estoque, invalida as concorrentes e gera o checklist.
 * Se o aceite não passa, nada fica gravado.
 *
 * Diferenças do simulador, todas do painel:
 *   - não passa pela trava de um CPF por proposta aberta (a Trilha sabe o que faz);
 *   - os dados de um comprador existente SÃO atualizados (é a Trilha digitando);
 *   - aceita imóvel do proprietário PF, que só sai por condição especial;
 *   - venda direta (sem corretor): a comissão fica com a Trilha, os números não mudam.
 *
 * Os números NUNCA vêm prontos do pedido: só a ordem da opção, ou as entradas da
 * condição especial. Tudo é recalculado aqui pela calculadora conferida.
 */
@Service
@Transactional
public class NegociacaoService {

    private static final BigDecimal TOLERANCIA = new BigDecimal("0.000000001");

    private final SimuladorService simulador;
    private final PropostaRepository propostas;
    private final PropostaCorretorRepository divisoes;
    private final CompradorRepository compradores;
    private final ParceiroRepository parceiros;
    private final ContaRepository contas;
    private final DecisaoPropostaService decisoes;
    private final NegocioRepository negocios;

    public NegociacaoService(SimuladorService simulador, PropostaRepository propostas,
                             PropostaCorretorRepository divisoes, CompradorRepository compradores,
                             ParceiroRepository parceiros, ContaRepository contas,
                             DecisaoPropostaService decisoes, NegocioRepository negocios) {
        this.simulador = simulador;
        this.propostas = propostas;
        this.divisoes = divisoes;
        this.compradores = compradores;
        this.parceiros = parceiros;
        this.contas = contas;
        this.decisoes = decisoes;
        this.negocios = negocios;
    }

    public record Aberta(UUID propostaId, String codigo, UUID negocioId) {
    }

    public Aberta abrir(RecorteDeAcesso recorte, NegociacaoDto dados) {
        if (!recorte.admin()) throw new SemPermissaoException("Só a Trilha abre negociação.");

        SimuladorService.Negociavel unidade = simulador.negociavel(dados.empreendimentoId(), dados.imovelId());
        Incorporadora incorporadora = unidade.empreendimento().getIncorporadora();
        NegociacaoDto.Especial especial = dados.especial();

        Condicao condicao;
        OpcaoPagamento opcao = null;
        UUID principal;
        if (especial != null) {
            validarEspecial(especial);
            condicao = CalculadoraDeCondicao.calcular(especial.valorImovel(), especial.prazoMeses(),
                            especial.percentualEntrada(), especial.percentualAto(), especial.percentualComissao())
                    .orElseThrow(() -> new RegraDeNegocioException("Não consegui calcular esta condição."));
            if (!condicao.comissaoCabe()) {
                throw new RegraDeNegocioException("A comissão é maior que o que se paga parcelado. "
                        + "Aumente a entrada ou reduza o ato ou a comissão.");
            }
            principal = corretores(especial).stream().filter(NegociacaoDto.Fatia::ehPrincipal)
                    .map(NegociacaoDto.Fatia::parceiroId).findFirst().orElse(null);
        } else {
            if (dados.ordem() == null) {
                throw new RegraDeNegocioException("Escolha a condição de pagamento ou defina uma condição especial.");
            }
            opcao = unidade.opcoes().opcoes().stream().filter(o -> o.getOrdem() == dados.ordem().intValue())
                    .findFirst().orElse(null);
            condicao = opcao == null ? null : CalculadoraDeCondicao.calcular(unidade.imovel().getValor(),
                            opcao.getPrazoMeses(), opcao.getPercentualEntrada(), opcao.getPercentualAto(),
                            incorporadora.getPercentualComissao())
                    .filter(Condicao::comissaoCabe).orElse(null);
            if (condicao == null) {
                throw new RegraDeNegocioException("Esta condição de pagamento não vale mais para esta unidade.");
            }
            principal = dados.parceiroId();
        }

        // Todo corretor precisa ser parceiro da incorporadora dona da unidade, ou
        // Parceiro Trilha (sem incorporadora), que pode entrar em qualquer negócio.
        List<UUID> ids = especial != null ? corretores(especial).stream().map(NegociacaoDto.Fatia::parceiroId).toList()
                : principal == null ? List.of() : List.of(principal);
        Map<UUID, Parceiro> doNegocio = new HashMap<>();
        for (UUID id : ids) {
            Parceiro p = parceiros.findById(id)
                    .filter(x -> x.getIncorporadora() == null || x.getIncorporadora().getId().equals(incorporadora.getId()))
                    .orElseThrow(() -> new RegraDeNegocioException(
                            "Um dos corretores não é parceiro desta incorporadora nem Parceiro Trilha."));
            doNegocio.put(id, p);
        }

        Comprador comprador = gravarComprador(dados.comprador());

        Proposta p = new Proposta();
        p.setImovel(unidade.imovel());
        p.setEmpreendimento(unidade.empreendimento());
        p.setIncorporadora(incorporadora);
        p.setParceiro(principal == null ? null : doNegocio.get(principal));
        p.setComprador(comprador);
        p.setOrigem(PropostaOrigem.trilha);
        p.setStatus(PropostaStatus.enviada);
        p.setCriadaPor(contas.getReferenceById(recorte.usuario().id()));
        p.setValorImovel(especial != null ? especial.valorImovel() : unidade.imovel().getValor());
        p.setValorTabela(unidade.imovel().getValor());
        p.setCondicaoEspecial(especial != null);
        p.setMotivoCondicao(especial == null ? null : texto(especial.motivo()));
        p.setEscopo(unidade.opcoes().origem() == OpcoesQueValem.Origem.empreendimento
                ? PropostaEscopo.empreendimento : PropostaEscopo.incorporadora);
        p.setOpcaoPagamento(opcao);
        CondicaoCongelada.preencher(p, condicao);
        p.setCondicao(CondicaoCongelada.json(opcao == null ? 0 : opcao.getOrdem(), condicao));
        p.setObservacao(texto(dados.observacao()));
        p = propostas.saveAndFlush(p);

        // A divisão da comissão, congelada junto com a proposta.
        if (especial != null && !corretores(especial).isEmpty()) {
            List<DivisaoComissao.Fatia> fatias = corretores(especial).stream()
                    .map(f -> new DivisaoComissao.Fatia(f.parceiroId(), f.pontos())).toList();
            DivisaoComissao divisao = CalculadoraDeCondicao.dividirComissao(condicao, fatias);
            for (DivisaoComissao.Parte parte : divisao.corretores()) {
                PropostaCorretor linha = new PropostaCorretor();
                linha.setId(new PropostaCorretorId(p.getId(), parte.corretorId()));
                linha.setProposta(p);
                linha.setParceiro(doNegocio.get(parte.corretorId()));
                linha.setPrincipal(parte.corretorId().equals(principal));
                linha.setPercentual(parte.pontos());
                linha.setValorTotal(parte.total());
                linha.setValorMensal(parte.mensal());
                divisoes.save(linha);
            }
            divisoes.flush();
        }

        DecisaoPropostaService.Aceita aceita = decisoes.aceitar(recorte, p.getId(), null);
        if (dados.vemDoSistemaAntigo()) {
            negocios.findById(aceita.negocioId()).orElseThrow().setDoSistemaAntigo(true);
        }
        return new Aberta(p.getId(), p.getCodigo(), aceita.negocioId());
    }

    /** As travas da condição especial que a validação de formato não pega. */
    private static void validarEspecial(NegociacaoDto.Especial e) {
        if (e.percentualAto().compareTo(e.percentualEntrada()) > 0) {
            throw new RegraDeNegocioException("O ato não pode ser maior que a entrada.");
        }
        List<NegociacaoDto.Fatia> fatias = corretores(e);
        Set<UUID> ids = new HashSet<>();
        for (NegociacaoDto.Fatia f : fatias) {
            if (!ids.add(f.parceiroId())) throw new RegraDeNegocioException("O mesmo corretor aparece duas vezes na divisão.");
        }
        BigDecimal soma = fatias.stream().map(NegociacaoDto.Fatia::pontos).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (soma.compareTo(e.percentualComissao().add(TOLERANCIA)) > 0) {
            throw new RegraDeNegocioException("A soma das partes dos corretores passa da comissão total.");
        }
        if (!fatias.isEmpty() && fatias.stream().filter(NegociacaoDto.Fatia::ehPrincipal).count() != 1) {
            throw new RegraDeNegocioException("Marque um corretor como principal.");
        }
    }

    private static List<NegociacaoDto.Fatia> corretores(NegociacaoDto.Especial e) {
        return e.corretores() == null ? List.of() : e.corretores();
    }

    /** O comprador é uma pessoa só, pelo CPF. Aqui, ao contrário do simulador, os dados são atualizados. */
    private Comprador gravarComprador(EnvioPropostaDto.Comprador dados) {
        String cpf = digitos(dados.cpf());
        Comprador c = compradores.findByCpf(cpf).orElseGet(Comprador::new);
        c.setCpf(cpf);
        c.setNome(dados.nome().trim());
        c.setEmail(dados.email().trim().toLowerCase());
        c.setTelefone(digitos(dados.telefone()));
        return compradores.saveAndFlush(c);
    }

    private static String texto(String t) {
        return t == null || t.isBlank() ? null : t.trim();
    }
}
