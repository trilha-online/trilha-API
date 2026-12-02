package online.trilha.api.simulador;

import online.trilha.api.condicao.CalculadoraDeCondicao;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelRepository;
import online.trilha.api.condicao.Condicao;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.opcaopagamento.OpcaoPagamento;
import online.trilha.api.opcaopagamento.OpcaoPagamentoRepository;
import online.trilha.api.opcaopagamento.OpcoesQueValem;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * O simulador público — o lib/simulador.ts do painel. Quem chega aqui não está
 * logado. A regra: cada método devolve uma forma FIXA, montada no código;
 * nenhum aceita "quais campos" ou "qual filtro" como parâmetro. É isso que
 * impede a rota pública de virar uma consulta livre ao banco.
 *
 * O que não é simulável responde 404, igual a "não existe": um link antigo
 * para um imóvel vendido ou um empreendimento tirado do ar não mostra nada.
 */
@Service
@Transactional(readOnly = true)
public class SimuladorService {

    private final SimuladorRepository simulador;
    private final ImovelRepository imoveis;
    private final OpcaoPagamentoRepository opcoes;

    public SimuladorService(SimuladorRepository simulador, ImovelRepository imoveis,
                            OpcaoPagamentoRepository opcoes) {
        this.simulador = simulador;
        this.imoveis = imoveis;
        this.opcoes = opcoes;
    }

    public List<SimuladorDto.Empreendimento> empreendimentos() {
        return simulador.simulaveis().stream()
                .map(e -> new SimuladorDto.Empreendimento(e.getId(), e.getNome(), e.getIncorporadora().getNome()))
                .toList();
    }

    public List<SimuladorDto.Unidade> unidades(UUID empreendimentoId) {
        simulavel(empreendimentoId);
        return imoveis.aVendaDoEmpreendimento(empreendimentoId).stream().map(SimuladorService::unidade).toList();
    }

    /**
     * A simulação de uma unidade. A conta é a da calculadora conferida com o
     * painel. A comissão entra no cálculo mesmo sem aparecer, porque é ela que
     * diz se a condição fecha — e condição que não fecha some: o cliente não
     * pode receber uma oferta que a incorporadora não honra.
     */
    public SimuladorDto.Simulacao simular(UUID empreendimentoId, UUID imovelId) {
        Empreendimento e = simulavel(empreendimentoId);
        Imovel imovel = imoveis.aVendaDoEmpreendimento(empreendimentoId).stream()
                .filter(i -> i.getId().equals(imovelId))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade não encontrada."));

        var incorporadora = e.getIncorporadora();
        OpcoesQueValem valem = OpcoesQueValem.resolver(opcoes.daIncorporadora(incorporadora.getId()), e.getId());

        List<SimuladorDto.Condicao> condicoes = new ArrayList<>();
        for (OpcaoPagamento o : valem.opcoes()) {
            CalculadoraDeCondicao.calcular(imovel.getValor(), o.getPrazoMeses(), o.getPercentualEntrada(),
                            o.getPercentualAto(), incorporadora.getPercentualComissao())
                    .filter(c -> c.comissaoCabe())
                    .ifPresent(c -> condicoes.add(new SimuladorDto.Condicao(o.getOrdem(), c.prazoMeses(),
                            c.percentualEntrada(), c.percentualAto(), c.ato(), c.parcela(), c.primeiraParcela(),
                            c.saldoFinanciar(), c.entrada(), c.base())));
        }

        return new SimuladorDto.Simulacao(e.getId(), e.getNome(), incorporadora.getNome(), unidade(imovel),
                imovel.getValor(), valem.origem(), condicoes);
    }

    /** A escolha do corretor, conferida agora: o que vai congelado na proposta. */
    public record Escolha(Empreendimento empreendimento, Imovel imovel, OpcoesQueValem.Origem origem,
                          OpcaoPagamento opcao, Condicao condicao) {
    }

    /**
     * Refaz a simulação no momento do envio. Não é redundância: é o que garante
     * que a unidade ainda está à venda e que os números são os de agora, não os
     * da tela que o corretor abriu há meia hora.
     */
    public Escolha escolher(UUID empreendimentoId, UUID imovelId, int ordem) {
        Empreendimento e = simulador.simulaveis().stream()
                .filter(x -> x.getId().equals(empreendimentoId))
                .findFirst()
                .orElseThrow(SimuladorService::unidadeSaiu);
        Imovel imovel = imoveis.aVendaDoEmpreendimento(empreendimentoId).stream()
                .filter(i -> i.getId().equals(imovelId))
                .findFirst()
                .orElseThrow(SimuladorService::unidadeSaiu);

        var incorporadora = e.getIncorporadora();
        OpcoesQueValem valem = OpcoesQueValem.resolver(opcoes.daIncorporadora(incorporadora.getId()), e.getId());
        OpcaoPagamento opcao = valem.opcoes().stream()
                .filter(o -> o.getOrdem() == ordem)
                .findFirst()
                .orElseThrow(SimuladorService::condicaoSaiu);
        Condicao condicao = CalculadoraDeCondicao.calcular(imovel.getValor(), opcao.getPrazoMeses(),
                        opcao.getPercentualEntrada(), opcao.getPercentualAto(), incorporadora.getPercentualComissao())
                .filter(Condicao::comissaoCabe)
                .orElseThrow(SimuladorService::condicaoSaiu);
        return new Escolha(e, imovel, valem.origem(), opcao, condicao);
    }

    /** A unidade que a Trilha vai negociar, com as opções que valem (vazias no proprietário PF). */
    public record Negociavel(Empreendimento empreendimento, Imovel imovel, OpcoesQueValem opcoes) {
    }

    /**
     * Para a negociação da Trilha: a mesma conferência do simulador (unidade
     * disponível, com valor, empreendimento e incorporadora no ar), mas
     * aceitando o imóvel do proprietário PF.
     */
    public Negociavel negociavel(UUID empreendimentoId, UUID imovelId) {
        Empreendimento e = simulador.negociavel(empreendimentoId).orElseThrow(SimuladorService::unidadeSaiu);
        Imovel imovel = imoveis.aVendaDoEmpreendimento(empreendimentoId).stream()
                .filter(i -> i.getId().equals(imovelId))
                .findFirst()
                .orElseThrow(SimuladorService::unidadeSaiu);
        return new Negociavel(e, imovel,
                OpcoesQueValem.resolver(opcoes.daIncorporadora(e.getIncorporadora().getId()), e.getId()));
    }

    private static RegraDeNegocioException unidadeSaiu() {
        return new RegraDeNegocioException("Esta unidade não está mais disponível. Volte e escolha outra unidade.");
    }

    private static RegraDeNegocioException condicaoSaiu() {
        return new RegraDeNegocioException(
                "Esta condição de pagamento não vale mais para esta unidade. Refaça a simulação.");
    }

    private Empreendimento simulavel(UUID empreendimentoId) {
        return simulador.simulaveis().stream()
                .filter(e -> e.getId().equals(empreendimentoId))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Empreendimento não encontrado."));
    }

    private static SimuladorDto.Unidade unidade(Imovel i) {
        return new SimuladorDto.Unidade(i.getId(), i.getIdentificacao(), i.getTipologia(), i.getMetrosQuadrados(),
                i.getNumQuartos(), i.getNumSuites(), i.getNumVagas());
    }
}
