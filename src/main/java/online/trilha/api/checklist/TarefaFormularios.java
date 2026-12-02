package online.trilha.api.checklist;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** O que chega nas escritas de uma tarefa do checklist. */
public final class TarefaFormularios {

    private TarefaFormularios() {
    }

    /** Tudo opcional: marcar uma confirmação não pede nada. */
    public record Conclusao(String referenciaExterna, String observacao, LocalDate emitidoEm, LocalDate validoAte) {
        static final Conclusao VAZIA = new Conclusao(null, null, null, null);
    }

    public record Veredito(@NotNull(message = "Informe se foi aprovado") Boolean aprovado, String observacao) {
    }

    public record Dispensa(@NotBlank(message = "Escreva por que esta tarefa não se aplica.") String motivo) {
    }

    public record Validade(@NotNull(message = "Informe a data de validade") LocalDate validoAte) {
    }

    /** Nº da apólice, link do Autentique, id da cobrança — o que servir para achar depois. Vazio apaga. */
    public record Referencia(String referencia) {
    }
}
