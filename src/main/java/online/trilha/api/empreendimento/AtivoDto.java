package online.trilha.api.empreendimento;

import jakarta.validation.constraints.NotNull;

/** Liga ou desliga: true = no ar, false = fora do ar. */
public record AtivoDto(@NotNull(message = "Informe se fica ativo (true) ou não (false)") Boolean ativo) {
}
