package online.trilha.api.proposta;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Proposta para leitura. Sem os dados do comprador: eles dependem da fase do
 * negócio e de quem pergunta, e entram no detalhe do negócio.
 */
public record PropostaDto(
        UUID id,
        String codigo,
        PropostaStatus status,
        PropostaOrigem origem,
        UUID incorporadoraId,
        UUID empreendimentoId,
        String empreendimento,
        UUID imovelId,
        String unidade,
        UUID corretorPrincipalId,
        boolean condicaoEspecial,
        BigDecimal valorImovel,
        Integer prazoMeses,
        BigDecimal valorAto,
        BigDecimal valorEntrada,
        BigDecimal valorParcela,
        BigDecimal valorSaldo,
        BigDecimal percentualComissao,
        String motivoDecisao,
        OffsetDateTime decididaEm,
        OffsetDateTime criadaEm
) {

    public PropostaDto(Proposta p) {
        this(p.getId(), p.getCodigo(), p.getStatus(), p.getOrigem(),
                p.getIncorporadora().getId(),
                p.getEmpreendimento().getId(), p.getEmpreendimento().getNome(),
                p.getImovel().getId(), p.getImovel().getIdentificacao(),
                p.getParceiro() == null ? null : p.getParceiro().getId(),
                p.isCondicaoEspecial(), p.getValorImovel(), p.getPrazoMeses(),
                p.getValorAto(), p.getValorEntrada(), p.getValorParcela(), p.getValorSaldo(),
                p.getPercentualComissao(), p.getMotivoDecisao(), p.getDecididaEm(), p.getCreatedAt());
    }
}
