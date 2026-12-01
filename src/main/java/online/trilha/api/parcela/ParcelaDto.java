package online.trilha.api.parcela;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Uma parcela da trilha. Todos que veem recebem o básico (número, vencimento,
 * valor, situação, data do pagamento). O rateio vai para o admin e para os
 * corretores na trilha; os campos do Asaas e do pagamento, só para o admin.
 * Campos ausentes não aparecem no JSON.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ParcelaDto(
        UUID id,
        int numero,
        LocalDate vencimento,
        BigDecimal valor,
        ParcelaStatus status,
        OffsetDateTime pagoEm,
        Rateio rateio,
        Controle controle
) {

    /** Quanto da parcela vai para cada parte. O detalhe por corretor está nos repasses. */
    public record Rateio(BigDecimal vendedor, BigDecimal corretores, BigDecimal trilha) {
    }

    /** O que só a Trilha usa: o que entrou de fato e a cobrança no Asaas. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Controle(BigDecimal valorPago, boolean pagaNoSistemaAntigo, String observacao,
                           String asaasCobrancaId, String asaasStatus, String asaasLink,
                           OffsetDateTime cobrancaGeradaEm, String cobrancaErro) {
    }

    static ParcelaDto basico(Parcela p) {
        return new ParcelaDto(p.getId(), p.getNumero(), p.getVencimento(), p.getValor(), p.getStatus(),
                p.getPagoEm(), null, null);
    }

    static ParcelaDto comRateio(Parcela p) {
        return new ParcelaDto(p.getId(), p.getNumero(), p.getVencimento(), p.getValor(), p.getStatus(),
                p.getPagoEm(), rateio(p), null);
    }

    static ParcelaDto completo(Parcela p) {
        return new ParcelaDto(p.getId(), p.getNumero(), p.getVencimento(), p.getValor(), p.getStatus(),
                p.getPagoEm(), rateio(p),
                new Controle(p.getValorPago(), p.isPagaNoSistemaAntigo(), p.getObservacao(),
                        p.getAsaasCobrancaId(), p.getAsaasStatus(), p.getAsaasLink(),
                        p.getCobrancaGeradaEm(), p.getCobrancaErro()));
    }

    private static Rateio rateio(Parcela p) {
        return p.getValorVendedor() == null ? null
                : new Rateio(p.getValorVendedor(), p.getValorCorretores(), p.getValorTrilha());
    }
}
