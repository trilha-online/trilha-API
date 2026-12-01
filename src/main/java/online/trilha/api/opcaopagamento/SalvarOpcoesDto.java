package online.trilha.api.opcaopagamento;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * As opções de pagamento que passam a valer — a lista inteira, na ordem
 * (a primeira é a opção 1). Lista vazia apaga todas: no empreendimento, ele
 * volta a usar o padrão da incorporadora.
 *
 * @param percentualComissao só no padrão da incorporadora: a comissão é dela,
 *                           não de cada opção nem de cada empreendimento. Nulo = não muda.
 */
public record SalvarOpcoesDto(
        @NotNull(message = "Informe a lista de opções (vazia apaga todas)")
        @Size(max = 4, message = "No máximo 4 opções")
        List<@Valid @NotNull Opcao> opcoes,

        @DecimalMin(value = "0", message = "A comissão precisa ser um percentual entre 0 e 100")
        @DecimalMax(value = "100", message = "A comissão precisa ser um percentual entre 0 e 100")
        BigDecimal percentualComissao
) {

    /**
     * Só três campos são livres. O que se paga durante a trilha (entrada − ato)
     * e o saldo (100% − entrada) são consequência: não se digitam nem se guardam.
     *
     * @param percentualAto nulo = sem ato
     */
    public record Opcao(
            @NotNull(message = "Informe a entrada")
            @DecimalMin(value = "0", inclusive = false, message = "A entrada precisa ser maior que 0")
            @DecimalMax(value = "100", message = "A entrada vai até 100%")
            BigDecimal percentualEntrada,

            @DecimalMin(value = "0", message = "O ato não pode ser negativo")
            @DecimalMax(value = "100", message = "O ato vai até 100%")
            BigDecimal percentualAto,

            @NotNull(message = "Informe o tempo de Trilha")
            @Min(value = 12, message = "O tempo de Trilha precisa ficar entre 12 e 36 meses")
            @Max(value = 36, message = "O tempo de Trilha precisa ficar entre 12 e 36 meses")
            Integer prazoMeses
    ) {
    }
}
