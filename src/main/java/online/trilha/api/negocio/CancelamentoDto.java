package online.trilha.api.negocio;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Cancelar o negócio. O destino da unidade é escolha de quem cancela, sem
 * padrão: "volta a vender" e "sai do estoque" são decisões diferentes, e um
 * padrão escolhido por preguiça devolveria ao simulador uma unidade que a
 * incorporadora acabou de retirar (comentário da tela do painel).
 */
public record CancelamentoDto(
        @NotBlank(message = "Escreva o motivo do cancelamento.") String motivo,
        @NotNull(message = "Escolha se a unidade volta a ser vendida ou sai do estoque.") Destino destino
) {
    public enum Destino {
        /** Volta para a prateleira (aparece de novo no simulador). */
        disponivel,
        /** Sai do estoque. */
        indisponivel
    }
}
