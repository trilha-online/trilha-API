package online.trilha.api.importacao;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Uma importação de estoque. Na lista vem sem linhas e sem plano; no detalhe, completa. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ImportacaoDto(
        UUID id,
        UUID incorporadoraId,
        String incorporadora,
        UUID empreendimentoId,
        String empreendimento,
        String arquivoNome,
        ImportacaoStatus status,
        String erro,
        String contexto,
        String empreendimentoDetectado,
        String enderecoDetectado,
        OffsetDateTime criadaEm,
        List<Linha> linhas,
        List<Desaparecida> desaparecidas,
        PlanoDeImportacao.Resumo resumo
) {

    /**
     * Uma linha lida, com o que o plano fará com ela. Plano, unidade atual e
     * valor atual só aparecem depois de escolhido o empreendimento.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Linha(UUID id, int ordem, String identificacao, String tipologia, BigDecimal valor,
                        Integer numQuartos, Integer numSuites, Integer numBanheiros, Integer numVagas,
                        BigDecimal metrosQuadrados, BigDecimal areaTotal, BigDecimal areaGarden,
                        String posicaoSolar, String numeroMatricula, String matriculaVaga, String observacao,
                        String origem, List<String> alertas, boolean incluir,
                        LinhaAcao acao, UUID imovelId, BigDecimal valorAtual) {
    }

    /** Unidade disponível que não veio no arquivo: sai do estoque (indisponível) ao aplicar. */
    public record Desaparecida(UUID imovelId, String identificacao, BigDecimal valor) {
    }

    static ImportacaoDto resumo(Importacao i) {
        return completo(i, null, null, null);
    }

    static ImportacaoDto completo(Importacao i, List<Linha> linhas, List<Desaparecida> desaparecidas,
                                  PlanoDeImportacao.Resumo resumo) {
        var e = i.getEmpreendimento();
        return new ImportacaoDto(i.getId(), i.getIncorporadora().getId(), i.getIncorporadora().getNome(),
                e == null ? null : e.getId(), e == null ? null : e.getNome(),
                i.getArquivoNome(), i.getStatus(), i.getErro(), i.getContexto(),
                i.getEmpreendimentoDetectado(), i.getEnderecoDetectado(), i.getCreatedAt(),
                linhas, desaparecidas, resumo);
    }
}
