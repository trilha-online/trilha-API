package online.trilha.api.condicao;

import java.math.BigDecimal;

/**
 * Uma condição de pagamento calculada para um imóvel: os reais que nascem
 * quando uma opção (percentuais e prazo) encontra o valor do imóvel.
 *
 * A parcela do comprador se divide em três — o que fica com a incorporadora,
 * a comissão dos corretores e a gestão da Trilha. O comprador não vê essa
 * divisão: para ele existe uma parcela só. Em toda parcela vale
 * incorporadoraMensal + comissaoMensal + gestao = parcela.
 *
 * @param base                  valor do imóvel corrigido pelo tempo de Trilha desta opção
 * @param ato                   parte da entrada paga no fechamento — vai inteira para a incorporadora
 * @param totalNaTrilha         o que sobra da entrada para diluir nas parcelas
 * @param saldoFinanciar        quitado no mês seguinte ao fim da Trilha; sem desconto de comissão
 * @param gestao                gestão da Trilha, igual em todos os meses
 * @param parcela               parcela cheia do comprador, já com a gestão; vale da segunda em diante
 * @param primeiraParcela       a primeira leva a sobra de centavos da divisão
 * @param comissaoTotal         comissão dos corretores, sobre o valor ajustado
 * @param comissaoMensal        a comissão diluída nos meses da Trilha (valor recorrente)
 * @param incorporadoraNaTrilha o que a incorporadora recebe na Trilha: entrada − comissão (inclui o ato)
 * @param incorporadoraMensal   o que ela recebe por mês (o ato não entra)
 * @param incorporadoraTotal    o total da venda para ela: valor ajustado − comissão
 * @param comissaoCabe          falso quando a comissão é maior que o que há para parcelar: a condição não fecha
 */
public record Condicao(
        int prazoMeses,
        BigDecimal percentualEntrada,
        BigDecimal percentualAto,
        BigDecimal percentualComissao,
        BigDecimal base,
        BigDecimal entrada,
        BigDecimal ato,
        BigDecimal totalNaTrilha,
        BigDecimal saldoFinanciar,
        BigDecimal gestao,
        BigDecimal parcela,
        BigDecimal primeiraParcela,
        boolean temSobra,
        BigDecimal comissaoTotal,
        BigDecimal comissaoMensal,
        BigDecimal incorporadoraNaTrilha,
        BigDecimal incorporadoraMensal,
        BigDecimal incorporadoraTotal,
        boolean comissaoCabe
) {
}
