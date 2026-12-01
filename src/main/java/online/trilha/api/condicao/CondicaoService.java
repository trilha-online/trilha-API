package online.trilha.api.condicao;

import online.trilha.api.condicao.CondicoesDoImovelDto.*;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelService;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.opcaopagamento.OpcaoPagamento;
import online.trilha.api.opcaopagamento.OpcaoPagamentoRepository;
import online.trilha.api.opcaopagamento.OpcoesQueValem;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class CondicaoService {

    private final ImovelService imoveis;
    private final OpcaoPagamentoRepository opcoes;

    public CondicaoService(ImovelService imoveis, OpcaoPagamentoRepository opcoes) {
        this.imoveis = imoveis;
        this.opcoes = opcoes;
    }

    /**
     * As condições de um imóvel que o recorte enxerga (fora dele = 404), com as
     * opções que valem para o empreendimento e a comissão da incorporadora.
     *
     * O que aparece segue o card de pagamento do painel: o admin e o vendedor
     * veem a divisão inteira da parcela; o corretor vê o que conversa com o
     * comprador e a própria comissão. As opções seguem a matriz — o Parceiro
     * Trilha não as vê logado (consulta pelo simulador), então recebe sem_opcoes.
     */
    public CondicoesDoImovelDto doImovel(RecorteDeAcesso recorte, UUID empreendimentoId, UUID imovelId) {
        Imovel imovel = imoveis.listarDoEmpreendimento(recorte, empreendimentoId).stream()
                .filter(i -> i.getId().equals(imovelId))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Imóvel não encontrado."));
        Incorporadora incorporadora = imovel.getEmpreendimento().getIncorporadora();

        OpcoesQueValem valem = OpcoesQueValem.resolver(
                opcoes.visiveisDaIncorporadora(incorporadora.getId(), recorte.admin(),
                        recorte.incorporadoraPropria(), recorte.incorporadoraVinculo()),
                empreendimentoId);

        if (valem.origem() == OpcoesQueValem.Origem.nenhuma) {
            return new CondicoesDoImovelDto(imovelId, imovel.getValor(), Situacao.sem_opcoes, null, List.of());
        }
        if (imovel.getValor() == null || imovel.getValor().signum() <= 0) {
            return new CondicoesDoImovelDto(imovelId, imovel.getValor(), Situacao.sem_valor, valem.origem(), List.of());
        }

        boolean completo = recorte.admin() || incorporadora.getId().equals(recorte.incorporadoraPropria());
        List<Item> itens = new ArrayList<>();
        for (OpcaoPagamento o : valem.opcoes()) {
            CalculadoraDeCondicao.calcular(imovel.getValor(), o.getPrazoMeses(), o.getPercentualEntrada(),
                            o.getPercentualAto(), incorporadora.getPercentualComissao())
                    .ifPresent(c -> itens.add(item(o.getOrdem(), c, completo)));
        }
        return new CondicoesDoImovelDto(imovelId, imovel.getValor(), Situacao.ok, valem.origem(), itens);
    }

    private static Item item(int ordem, Condicao c, boolean completo) {
        return new Item(ordem, c.prazoMeses(), c.percentualEntrada(), c.percentualAto(),
                c.ato(), c.parcela(), c.primeiraParcela(), c.saldoFinanciar(), c.entrada(), c.base(),
                c.comissaoCabe(),
                new Comissao(c.percentualComissao(), c.comissaoMensal(), c.comissaoTotal()),
                completo ? new Divisao(c.incorporadoraMensal(), c.comissaoMensal(), c.gestao(),
                        c.incorporadoraNaTrilha(), c.incorporadoraTotal()) : null);
    }
}
