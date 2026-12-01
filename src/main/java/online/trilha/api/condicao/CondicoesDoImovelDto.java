package online.trilha.api.condicao;

import com.fasterxml.jackson.annotation.JsonInclude;
import online.trilha.api.opcaopagamento.OpcoesQueValem.Origem;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * As condições de pagamento de um imóvel, prontas para a tela.
 *
 * @param situacao ok; sem_opcoes (a incorporadora não definiu formatos, ou quem
 *                 pergunta não vê as opções); sem_valor (o imóvel não tem valor)
 * @param origem   de onde vieram as opções: do empreendimento ou o padrão da incorporadora
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CondicoesDoImovelDto(
        UUID imovelId,
        BigDecimal valorImovel,
        Situacao situacao,
        Origem origem,
        List<Item> condicoes
) {

    public enum Situacao { ok, sem_opcoes, sem_valor }

    /**
     * Uma condição, organizada por quando o dinheiro sai: no ato, durante a
     * trilha e no saldo. É o que o corretor responde de cabeça no atendimento.
     *
     * @param valorFinal  valor do imóvel corrigido pelo tempo de Trilha (a base)
     * @param comissao    a comissão dos corretores — para todos os papéis logados
     * @param divisao     como a parcela se divide — só para o admin e o vendedor
     * @param comissaoCabe falso = a condição não fecha com a comissão atual; falar
     *                     com o vendedor antes de oferecer
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(int ordem, int prazoMeses, BigDecimal percentualEntrada, BigDecimal percentualAto,
                       BigDecimal ato, BigDecimal parcela, BigDecimal primeiraParcela, BigDecimal saldoFinanciar,
                       BigDecimal entrada, BigDecimal valorFinal, boolean comissaoCabe,
                       Comissao comissao, Divisao divisao) {
    }

    public record Comissao(BigDecimal percentual, BigDecimal mensal, BigDecimal total) {
    }

    /** O comprador não vê esta divisão: para ele existe uma parcela só. */
    public record Divisao(BigDecimal incorporadoraMensal, BigDecimal comissaoMensal, BigDecimal gestao,
                          BigDecimal incorporadoraNaTrilha, BigDecimal incorporadoraTotal) {
    }
}
