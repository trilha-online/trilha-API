package online.trilha.api.repasse;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Um lote de repasse: o Pix que sai para uma pessoa numa janela de repasse,
 * somando os repasses prontos dela. O dono do lote vê o que recebeu e em qual
 * chave; erro, tentativas e transferência do Asaas são só do admin. Os
 * repasses que formam o lote vêm só no detalhe.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoteDto(
        UUID id,
        LocalDate dataRef,
        RepasseBeneficiario beneficiario,
        String nomeBeneficiario,
        BigDecimal valor,
        LoteStatus status,
        String chavePix,
        String chavePixTipo,
        OffsetDateTime enviadoEm,
        OffsetDateTime concluidoEm,
        String erro,
        Integer tentativas,
        String asaasTransferenciaId,
        List<Composicao> repasses
) {

    /** De onde veio cada pedaço do lote: qual parcela de qual unidade. */
    public record Composicao(UUID negocioId, String unidade, int parcela, BigDecimal valor) {
    }

    static LoteDto de(RepasseLote l, boolean admin, List<Composicao> repasses) {
        return new LoteDto(l.getId(), l.getDataRef(), l.getBeneficiario(), l.getNomeBeneficiario(),
                l.getValor(), l.getStatus(), l.getChavePix(), l.getChavePixTipo(),
                l.getEnviadoEm(), l.getConcluidoEm(),
                admin ? l.getErro() : null,
                admin ? l.getTentativas() : null,
                admin ? l.getAsaasTransferenciaId() : null,
                repasses);
    }
}
