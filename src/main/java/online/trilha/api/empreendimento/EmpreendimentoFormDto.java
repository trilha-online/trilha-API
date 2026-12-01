package online.trilha.api.empreendimento;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Os dados de um empreendimento.
 *
 * @param incorporadoraId só na criação, e só o admin precisa informar: o vendedor
 *                        cria sempre para a própria incorporadora. Na edição é
 *                        ignorado — empreendimento não muda de incorporadora
 *                        (cadastro feito na errada: excluir e criar de novo).
 */
public record EmpreendimentoFormDto(
        @NotBlank(message = "Informe o nome do empreendimento")
        @Size(min = 2, message = "Nome muito curto")
        String nome,
        String endereco,
        UUID incorporadoraId
) {
}
