package online.trilha.api.parceiro;

import com.fasterxml.jackson.annotation.JsonInclude;
import online.trilha.api.negocio.NegocioStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * A visão consolidada do corretor (matriz de permissões, "Corretor no negócio",
 * decisão 3): todos os negócios dele que já estão na trilha, numa tela.
 *
 * Em destaque, o que é dele: comprador (só o nome), imóvel, preço inicial e
 * reajustado, tempo de trilha e a comissão dele. Com menos destaque, a visão
 * geral da parcela (visaoGeral).
 *
 * As somas da comissão (decisão de 09/dez):
 *   recebido = repasses concluídos + os pagos pelo sistema antigo;
 *   aReceber = repasses ainda por sair (aguardando pagamento, prontos, enviados, que falharam);
 *   total    = recebido + aReceber. Repasse cancelado (negócio cancelado) não entra.
 *
 * @param total    soma de todos os negócios da lista
 */
public record ComissaoDoCorretorDto(UUID corretorId, String corretor, BigDecimal total, BigDecimal recebido,
                                    BigDecimal aReceber, List<Negocio> negocios) {

    /**
     * @param precoInicial    o valor do imóvel na proposta
     * @param precoReajustado o valor do imóvel ao fim do prazo (a base da condição)
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Negocio(UUID negocioId, NegocioStatus status, String comprador, String empreendimento,
                          String unidade, BigDecimal precoInicial, BigDecimal precoReajustado, Tempo tempo,
                          Comissao comissao, VisaoGeral visaoGeral) {
    }

    /**
     * @param mesDaTrilha   pelo calendário: "mês 8 de 24" (1 no primeiro mês; para de contar
     *                      no cancelamento e no fim do prazo). Nulo sem data de início.
     * @param parcelasPagas quantas parcelas (sem o ato) o comprador já pagou
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Tempo(OffsetDateTime inicio, int prazoMeses, Integer mesDaTrilha, int parcelasPagas) {
    }

    public record Comissao(boolean principal, BigDecimal percentual, BigDecimal valorMensal, BigDecimal total,
                           BigDecimal recebido, BigDecimal aReceber) {
    }

    /** Quanto o comprador paga por mês e para onde vai (de uma parcela comum, a 2ª quando existe). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record VisaoGeral(BigDecimal valorParcela, BigDecimal vendedor, BigDecimal corretores, BigDecimal trilha) {
    }
}
