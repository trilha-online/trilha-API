package online.trilha.api.repasse;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Os repasses de um negócio que quem pergunta enxerga, com as somas no topo.
 * Para o corretor é "quanto tenho a receber, quanto já recebi, quanto falta";
 * para o vendedor, o mesmo do lado dele; para o admin, o negócio inteiro.
 *
 * @param total    soma dos repasses que não foram cancelados
 * @param recebido soma dos concluídos (o Pix caiu)
 * @param aReceber total menos recebido
 */
public record RepassesDto(BigDecimal total, BigDecimal recebido, BigDecimal aReceber, List<Item> repasses) {

    /** Um repasse. Erro, tentativas e lote só para o admin. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(UUID id, int parcela, LocalDate vencimento, RepasseBeneficiario beneficiario,
                       UUID corretorId, String corretor, BigDecimal valor, RepasseStatus status,
                       OffsetDateTime enviadoEm, OffsetDateTime concluidoEm,
                       String erro, Integer tentativas, UUID loteId) {
    }
}
