package online.trilha.api.proposta;

import online.trilha.api.aviso.Aviso;
import online.trilha.api.aviso.AvisoRepository;
import online.trilha.api.comprador.Comprador;
import online.trilha.api.comprador.CompradorRepository;
import online.trilha.api.conta.ContaRepository;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.condicao.Condicao;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.infra.security.UsuarioLogado;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.parceiro.ParceiroOrigem;
import online.trilha.api.parceiro.ParceiroRepository;
import online.trilha.api.opcaopagamento.OpcoesQueValem;
import online.trilha.api.simulador.SimuladorService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static online.trilha.api.infra.validacao.Documentos.digitos;

/**
 * O envio da proposta pelo simulador — o enviarProposta do painel, com a trava
 * de CPF que era o gatilho proposta_trava_cpf do banco.
 *
 * Quem envia é o CORRETOR (decidido em 02/dez): ele atende o comprador e
 * escolhem juntos a unidade e a condição. Como no painel, o envio não exige
 * login: o corretor logado envia direto; o sem login se identifica no
 * formulário, e o corretor novo nasce cadastrado na hora, pendente de primeiro
 * acesso (com convite). Quem já tem login precisa entrar antes.
 *
 * Tudo numa transação: se a proposta não entra, não fica cadastro de corretor
 * nem de comprador para trás.
 */
@Service
@Transactional
public class EnvioPropostaService {

    /**
     * Uma proposta aberta por CPF (decisão de 27/out no painel). A frase não diz
     * qual corretor nem qual unidade: quem digita um CPF não precisa saber de
     * quem é a outra proposta.
     */
    static final String AVISO_PROPOSTA_ABERTA =
            "Já existe uma proposta em análise para este CPF. Aguarde a resposta da Trilha ou fale com a equipe.";

    private static final int DIAS_DE_CONVITE = 7;
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final SimuladorService simulador;
    private final PropostaRepository propostas;
    private final CompradorRepository compradores;
    private final ParceiroRepository parceiros;
    private final ContaRepository contas;
    private final AvisoRepository avisos;
    private final JsonMapper json = JsonMapper.builder().build();

    public EnvioPropostaService(SimuladorService simulador, PropostaRepository propostas,
                                CompradorRepository compradores, ParceiroRepository parceiros,
                                ContaRepository contas, AvisoRepository avisos) {
        this.simulador = simulador;
        this.propostas = propostas;
        this.compradores = compradores;
        this.parceiros = parceiros;
        this.contas = contas;
        this.avisos = avisos;
    }

    /** O que volta para a tela. corretorNovo = o cadastro nasceu agora, com convite de primeiro acesso. */
    public record Enviada(UUID propostaId, String codigo, boolean corretorNovo) {
    }

    /** @param usuario quem está logado, ou nulo (o simulador é público) */
    public Enviada enviar(UsuarioLogado usuario, EnvioPropostaDto dados) {
        // ------------------------------------------------------ quem envia
        Parceiro logado = null;
        if (usuario != null) {
            if (usuario.tipo() != ContaTipo.parceiro) {
                throw new SemPermissaoException("Pelo simulador, quem envia proposta é o corretor. "
                        + "A Trilha abre propostas pela negociação.");
            }
            logado = parceiros.ativoDaConta(usuario.id())
                    .orElseThrow(() -> new SemPermissaoException("Seu cadastro de corretor não está ativo. Fale com a Trilha."));
        } else {
            if (dados.corretor() == null) throw new RegraDeNegocioException("Informe os seus dados de corretor.");
            if (!"incorporadora".equals(dados.vinculo()) && !"trilha".equals(dados.vinculo())) {
                throw new RegraDeNegocioException("Diga qual é o seu vínculo: corretor da incorporadora ou Parceiro Trilha.");
            }
        }

        // -------------------------------------------- a unidade, conferida agora
        SimuladorService.Escolha escolha = simulador.escolher(dados.empreendimentoId(), dados.imovelId(), dados.ordem());
        UUID incorporadoraId = escolha.empreendimento().getIncorporadora().getId();

        // Corretor de incorporadora vende o estoque DELA. Quem trabalha com mais
        // de uma é cadastrado como Parceiro Trilha, que vende qualquer unidade.
        if (logado != null && logado.getIncorporadora() != null
                && !logado.getIncorporadora().getId().equals(incorporadoraId)) {
            throw new RegraDeNegocioException("Seu cadastro é de parceiro de outra incorporadora. "
                    + "Para vender esta unidade, fale com a Trilha sobre ser Parceiro Trilha.");
        }

        // ------------------------------------------ uma proposta aberta por CPF
        // Antes de cadastrar corretor: proposta que não vai entrar não deixa
        // cadastro para trás. A garantia de verdade vem depois, com a trava.
        String cpf = digitos(dados.comprador().cpf());
        compradores.findByCpf(cpf).ifPresent(c -> {
            if (propostas.temPropostaAberta(c.getId())) throw new RegraDeNegocioException(AVISO_PROPOSTA_ABERTA);
        });

        // ------------------------------------------------------- o corretor
        boolean corretorNovo = false;
        Parceiro corretor = logado;
        if (corretor == null) {
            Incorporadora doCorretor = "trilha".equals(dados.vinculo()) ? null : escolha.empreendimento().getIncorporadora();
            var resolvido = resolverCorretor(dados.corretor(), doCorretor);
            corretor = resolvido.parceiro();
            corretorNovo = resolvido.novo();
        }

        // ------------------------------------------------------ o comprador
        Comprador comprador = acharOuCriarComprador(dados.comprador());
        compradores.travar(comprador.getId());
        if (propostas.temPropostaAberta(comprador.getId())) throw new RegraDeNegocioException(AVISO_PROPOSTA_ABERTA);

        // ----------------------------------------------------------- gravar
        Condicao c = escolha.condicao();
        Proposta p = new Proposta();
        p.setImovel(escolha.imovel());
        p.setEmpreendimento(escolha.empreendimento());
        p.setIncorporadora(escolha.empreendimento().getIncorporadora());
        p.setParceiro(corretor);
        p.setComprador(comprador);
        p.setStatus(PropostaStatus.enviada);
        p.setOrigem(PropostaOrigem.simulador);
        p.setEscopo(escolha.origem() == OpcoesQueValem.Origem.empreendimento
                ? PropostaEscopo.empreendimento : PropostaEscopo.incorporadora);
        p.setOpcaoPagamento(escolha.opcao());
        p.setValorImovel(escolha.imovel().getValor());
        p.setPrazoMeses(c.prazoMeses());
        p.setPercentualAto(c.percentualAto());
        p.setPercentualEntrada(c.percentualEntrada());
        p.setPercentualComissao(c.percentualComissao());
        p.setValorBase(c.base());
        p.setValorAto(c.ato());
        p.setValorParcela(c.parcela());
        p.setValorEntrada(c.entrada());
        p.setValorSaldo(c.saldoFinanciar());
        p.setCondicao(condicaoCongelada(escolha.opcao().getOrdem(), c));
        p.setObservacao(dados.observacao() == null || dados.observacao().isBlank() ? null : dados.observacao().trim());
        if (usuario != null) p.setCriadaPor(contas.getReferenceById(usuario.id()));
        Proposta gravada = propostas.saveAndFlush(p);

        avisarATrilha(gravada, corretor, escolha);
        // A confirmação por WhatsApp ao corretor e o convite de primeiro acesso
        // (para o corretor novo) saem pela fila de mensagens — Sprint 7.
        return new Enviada(gravada.getId(), gravada.getCodigo(), corretorNovo);
    }

    // ---------------------------------------------------------------- corretor

    private record Resolvido(Parceiro parceiro, boolean novo) {
    }

    /**
     * O corretor que não está logado. Três casos, e a diferença é ter ou não
     * porta de entrada:
     *   não existe      → nasce cadastrado, sem login, com convite de primeiro acesso;
     *   existe COM login → barra: ele tem conta, que entre por ela;
     *   existe SEM login → pendente de uma proposta anterior: reaproveita.
     * Identidade é e-mail OU documento.
     */
    private Resolvido resolverCorretor(EnvioPropostaDto.Corretor dados, Incorporadora incorporadora) {
        UUID incorporadoraId = incorporadora == null ? null : incorporadora.getId();
        String email = dados.email().trim().toLowerCase();
        String documento = digitos(dados.documento());
        List<Parceiro> existentes = parceiros.porEmailOuDocumento(email, documento.isEmpty() ? null : documento);

        if (existentes.stream().anyMatch(p -> p.getConta() != null)) {
            throw new RegraDeNegocioException("Este e-mail já está cadastrado na nossa base. Entre na sua conta "
                    + "antes de enviar a proposta, ou fale com a equipe da Trilha.");
        }
        var pendente = existentes.stream()
                .filter(p -> incorporadoraId == null ? p.getIncorporadora() == null
                        : p.getIncorporadora() != null && p.getIncorporadora().getId().equals(incorporadoraId))
                .findFirst();
        if (pendente.isPresent()) return new Resolvido(pendente.get(), false);

        Parceiro novo = new Parceiro();
        novo.setIncorporadora(incorporadora);
        novo.setNome(dados.nome().trim());
        novo.setDocumento(documento.isEmpty() ? null : documento);
        novo.setCreci(dados.creci() == null || dados.creci().isBlank() ? null : dados.creci().trim());
        novo.setEmail(email);
        novo.setTelefone(digitos(dados.telefone()));
        novo.setAtivo(true);
        novo.setOrigem(ParceiroOrigem.proposta);
        // O cadastro nasce ativo; o LOGIN só nasce quando ele usar o convite,
        // que prova que aquele WhatsApp é dele.
        byte[] token = new byte[24];
        ALEATORIO.nextBytes(token);
        novo.setConviteToken(HexFormat.of().formatHex(token));
        novo.setConviteExpiraEm(OffsetDateTime.now().plusDays(DIAS_DE_CONVITE));
        return new Resolvido(parceiros.saveAndFlush(novo), true);
    }

    // ---------------------------------------------------------------- comprador

    /**
     * O comprador é uma pessoa só, pelo CPF. Comprador que JÁ EXISTE não é
     * alterado aqui (decisão de 27/out): esta é a rota pública, e se ela
     * atualizasse o contato, qualquer um que digitasse um CPF conhecido trocaria
     * o telefone para onde vão o link de acompanhamento e a minuta.
     */
    private Comprador acharOuCriarComprador(EnvioPropostaDto.Comprador dados) {
        String cpf = digitos(dados.cpf());
        return compradores.findByCpf(cpf).orElseGet(() -> {
            Comprador novo = new Comprador();
            novo.setNome(dados.nome().trim());
            novo.setCpf(cpf);
            novo.setEmail(dados.email().trim().toLowerCase());
            novo.setTelefone(digitos(dados.telefone()));
            return compradores.saveAndFlush(novo);
        });
    }

    // ---------------------------------------------------------------- apoio

    /** O retrato da condição no dia, em JSON, com os mesmos nomes de campo do painel. */
    private String condicaoCongelada(int ordem, Condicao c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ordem", ordem);
        m.put("prazoMeses", c.prazoMeses());
        m.put("percentualEntrada", c.percentualEntrada());
        m.put("percentualAto", c.percentualAto());
        m.put("percentualComissao", c.percentualComissao());
        m.put("base", c.base());
        m.put("entrada", c.entrada());
        m.put("ato", c.ato());
        m.put("totalNaTrilha", c.totalNaTrilha());
        m.put("saldoFinanciar", c.saldoFinanciar());
        m.put("gestao", c.gestao());
        m.put("parcela", c.parcela());
        m.put("primeiraParcela", c.primeiraParcela());
        m.put("temSobra", c.temSobra());
        m.put("comissaoTotal", c.comissaoTotal());
        m.put("comissaoMensal", c.comissaoMensal());
        m.put("incorporadoraNaTrilha", c.incorporadoraNaTrilha());
        m.put("incorporadoraMensal", c.incorporadoraMensal());
        m.put("incorporadoraTotal", c.incorporadoraTotal());
        m.put("comissaoCabe", c.comissaoCabe());
        return json.writeValueAsString(m);
    }

    /** O sino da Trilha: proposta nova para analisar. */
    private void avisarATrilha(Proposta p, Parceiro corretor, SimuladorService.Escolha escolha) {
        Aviso a = new Aviso();
        a.setChave("proposta-nova:" + p.getId());
        a.setTipo("proposta_nova");
        a.setTitulo("Nova proposta " + p.getCodigo());
        a.setTexto(escolha.imovel().getIdentificacao() + " · " + escolha.empreendimento().getNome()
                + " — corretor " + corretor.getNome());
        a.setLink("/propostas/" + p.getId());
        avisos.save(a);
    }
}
