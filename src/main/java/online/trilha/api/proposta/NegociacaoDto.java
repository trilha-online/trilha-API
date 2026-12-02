package online.trilha.api.proposta;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * A negociação aberta pela Trilha: a proposta que já nasce aceita.
 *
 * Dois caminhos:
 *   condição do cadastro — ordem da opção + parceiroId (nulo = venda direta da Trilha);
 *   condição especial    — especial preenchido (ordem e parceiroId são ignorados).
 *
 * @param doSistemaAntigo trilha trazida do sistema antigo: o negócio nasce marcado,
 *                        sem WhatsApp automático (decisão de 16/nov no painel)
 */
public record NegociacaoDto(
        @NotNull(message = "Informe o empreendimento") UUID empreendimentoId,
        @NotNull(message = "Informe a unidade") UUID imovelId,
        Integer ordem,
        UUID parceiroId,
        @Valid Especial especial,
        @NotNull(message = "Informe os dados do comprador") @Valid EnvioPropostaDto.Comprador comprador,
        String observacao,
        Boolean doSistemaAntigo
) {

    /** Ausente vale "não" (no Jackson 3, primitivo ausente vira erro 400). */
    public boolean vemDoSistemaAntigo() {
        return Boolean.TRUE.equals(doSistemaAntigo);
    }

    /**
     * Condição definida à mão. Percentuais sobre o VALOR FINAL, com as mesmas
     * travas das opções cadastradas.
     *
     * @param corretores vazio = toda a comissão fica com a Trilha. Pontos do valor final.
     */
    public record Especial(
            @NotNull(message = "Informe o valor do imóvel") @Positive(message = "Informe o valor do imóvel") BigDecimal valorImovel,
            @NotNull(message = "Informe a entrada")
            @DecimalMin(value = "0", inclusive = false, message = "Entrada inválida")
            @DecimalMax(value = "100", message = "Entrada inválida") BigDecimal percentualEntrada,
            @NotNull(message = "Informe o ato")
            @DecimalMin(value = "0", message = "Ato inválido")
            @DecimalMax(value = "100", message = "Ato inválido") BigDecimal percentualAto,
            @NotNull(message = "Informe o prazo")
            @Min(value = 12, message = "O prazo precisa ficar entre 12 e 36 meses")
            @Max(value = 36, message = "O prazo precisa ficar entre 12 e 36 meses") Integer prazoMeses,
            @NotNull(message = "Informe a comissão")
            @DecimalMin(value = "0", message = "Comissão inválida")
            @DecimalMax(value = "100", message = "Comissão inválida") BigDecimal percentualComissao,
            List<@Valid @NotNull Fatia> corretores,
            String motivo
    ) {
    }

    public record Fatia(
            @NotNull(message = "Informe o corretor") UUID parceiroId,
            @NotNull(message = "Informe a parte de cada corretor")
            @Positive(message = "Informe a parte de cada corretor") BigDecimal pontos,
            Boolean principal
    ) {

        public boolean ehPrincipal() {
            return Boolean.TRUE.equals(principal);
        }
    }
}
