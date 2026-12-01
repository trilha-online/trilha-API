package online.trilha.api.simulador;

import online.trilha.api.opcaopagamento.OpcoesQueValem.Origem;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * As formas fixas do simulador público. Nenhuma delas leva comissão, divisão
 * da parcela, dados do vendedor ou situação do estoque: só o que o cliente
 * precisa para simular.
 */
public final class SimuladorDto {

    private SimuladorDto() {
    }

    public record Empreendimento(UUID id, String nome, String incorporadora) {
    }

    public record Unidade(UUID id, String identificacao, String tipologia, BigDecimal metrosQuadrados,
                          Integer numQuartos, Integer numSuites, Integer numVagas) {
    }

    /**
     * Uma simulação: a unidade, o valor de hoje e as condições que fecham.
     *
     * @param valorImovel o valor da unidade no momento desta leitura (a proposta congela este número)
     * @param origem      de onde saíram as condições (vai congelado junto, na proposta)
     */
    public record Simulacao(UUID empreendimentoId, String empreendimento, String incorporadora,
                            Unidade unidade, BigDecimal valorImovel, Origem origem, List<Condicao> condicoes) {
    }

    /** O que o comprador vê de uma condição: no ato, durante a trilha e no saldo. */
    public record Condicao(int ordem, int prazoMeses, BigDecimal percentualEntrada, BigDecimal percentualAto,
                           BigDecimal ato, BigDecimal parcela, BigDecimal primeiraParcela,
                           BigDecimal saldoFinanciar, BigDecimal entrada, BigDecimal valorFinal) {
    }
}
