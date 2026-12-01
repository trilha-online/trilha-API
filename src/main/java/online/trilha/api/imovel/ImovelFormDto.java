package online.trilha.api.imovel;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/**
 * Os dados de uma unidade, como o formulário do painel. Na edição, a unidade
 * passa a ter exatamente estes dados (campo ausente = vazio), menos o status:
 * ausente = continua o mesmo.
 *
 * @param tipo   nulo = apartamento
 * @param status nulo = disponível na criação, o mesmo na edição
 */
public record ImovelFormDto(
        @NotBlank(message = "Informe a identificação da unidade")
        String identificacao,
        ImovelTipo tipo,
        ImovelStatus status,
        @Positive(message = "O valor precisa ser maior que zero") BigDecimal valor,
        String tipologia,
        @PositiveOrZero(message = "A área não pode ser negativa") BigDecimal metrosQuadrados,
        @PositiveOrZero(message = "A área não pode ser negativa") BigDecimal areaTotal,
        @PositiveOrZero(message = "A área não pode ser negativa") BigDecimal areaGarden,
        String posicaoSolar,
        @PositiveOrZero(message = "Não pode ser negativo") Integer numQuartos,
        @PositiveOrZero(message = "Não pode ser negativo") Integer numSuites,
        @PositiveOrZero(message = "Não pode ser negativo") Integer numBanheiros,
        @PositiveOrZero(message = "Não pode ser negativo") Integer numVagas,
        String numeroMatricula,
        String matriculaVaga,
        Boolean sacada,
        Boolean churrasqueira,
        String observacao
) {
}
