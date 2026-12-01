package online.trilha.api.opcaopagamento;

import java.math.BigDecimal;
import java.util.UUID;

/** Sem empreendimento = opção padrão da incorporadora. */
public record OpcaoPagamentoDto(
        UUID id,
        UUID incorporadoraId,
        UUID empreendimentoId,
        Short ordem,
        BigDecimal percentualEntrada,
        BigDecimal percentualAto,
        Short prazoMeses
) {

    public OpcaoPagamentoDto(OpcaoPagamento o) {
        this(o.getId(), o.getIncorporadora().getId(),
                o.getEmpreendimento() == null ? null : o.getEmpreendimento().getId(),
                o.getOrdem(), o.getPercentualEntrada(), o.getPercentualAto(), o.getPrazoMeses());
    }
}
