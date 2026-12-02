package online.trilha.api.proposta;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import online.trilha.api.infra.validacao.Cpf;
import online.trilha.api.infra.validacao.CpfOuCnpj;
import online.trilha.api.infra.validacao.Telefone;

import java.util.UUID;

/**
 * A proposta enviada pelo corretor no simulador. Ele atende o comprador,
 * escolhem juntos a unidade e a condição, e o corretor envia.
 *
 * @param ordem    a opção de pagamento escolhida (a ordem dela na lista do simulador)
 * @param corretor só para quem não está logado: quem é o corretor. Logado, o sistema já sabe
 * @param vinculo  só para quem não está logado: "incorporadora" (corretor da
 *                 incorporadora da unidade) ou "trilha" (Parceiro Trilha, independente)
 */
public record EnvioPropostaDto(
        @NotNull(message = "Informe o empreendimento") UUID empreendimentoId,
        @NotNull(message = "Informe a unidade") UUID imovelId,
        @NotNull(message = "Escolha a condição de pagamento") Integer ordem,
        @NotNull(message = "Informe os dados do comprador") @Valid Comprador comprador,
        @Valid Corretor corretor,
        String vinculo,
        String observacao
) {

    public record Comprador(
            @NotBlank(message = "Informe o nome do comprador") @Size(min = 3, message = "Nome muito curto") String nome,
            @NotBlank(message = "Informe o CPF do comprador") @Cpf String cpf,
            @NotBlank(message = "Informe o e-mail do comprador") @Email(message = "E-mail inválido") String email,
            @NotBlank(message = "Informe o telefone do comprador") @Telefone String telefone
    ) {
    }

    /** Dados bancários não entram aqui: só fazem sentido quando há o que receber. */
    public record Corretor(
            @NotBlank(message = "Informe o seu nome") @Size(min = 3, message = "Nome muito curto") String nome,
            @CpfOuCnpj String documento,
            String creci,
            @NotBlank(message = "Informe o seu e-mail") @Email(message = "E-mail inválido") String email,
            @NotBlank(message = "Informe o seu telefone") @Telefone String telefone
    ) {
    }
}
