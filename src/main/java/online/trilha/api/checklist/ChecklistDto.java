package online.trilha.api.checklist;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * O fechamento de um negócio: o andamento no topo e as etapas com as tarefas.
 *
 * @param esperando   de quem é a bola (atores com tarefa no nível aberto); vazio = tudo feito
 * @param nivelAberto o nível de etapa liberado agora; ausente quando tudo fechou
 * @param diasParado  dias desde a última tarefa concluída (ou desde o início)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChecklistDto(
        int progresso,
        List<ChecklistAtor> esperando,
        Integer nivelAberto,
        long diasParado,
        List<EtapaDto> etapas
) {

    public enum Situacao { concluida, liberada, bloqueada }

    public record EtapaDto(String nome, int nivel, Situacao situacao, int feitas, int total, List<TarefaDto> tarefas) {
    }

    /**
     * @param podeAbrirArquivos se quem pergunta pode abrir os anexos desta tarefa
     * @param arquivos          os anexos — só para quem pode abrir; ausente para os demais
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TarefaDto(
            UUID id, int ordem, String titulo, ChecklistAtor ator, ChecklistTipo tipo,
            boolean interna, boolean exigeValidade, boolean pedeConjuge, String instrucoes,
            ChecklistStatus status, String dispensaMotivo, String referenciaExterna, String observacao,
            LocalDate emitidoEm, LocalDate validoAte, OffsetDateTime concluidoEm,
            boolean podeAbrirArquivos, List<ArquivoDto> arquivos) {
    }

    /** Os dados do anexo. Para abrir: GET /api/v1/arquivos/{id}/link. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ArquivoDto(UUID id, String nomeOriginal, String tipoMime, Long tamanhoBytes,
                             ArquivoPessoa pessoa, OffsetDateTime enviadoEm) {

        ArquivoDto(ChecklistArquivo a) {
            this(a.getId(), a.getNomeOriginal(), a.getTipoMime(), a.getTamanhoBytes(), a.getPessoa(), a.getCreatedAt());
        }
    }
}
