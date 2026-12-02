package online.trilha.api.ficha;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import online.trilha.api.comum.EstadoCivil;
import online.trilha.api.comum.RegimeBens;
import online.trilha.api.infra.validacao.Cpf;
import online.trilha.api.infra.validacao.Telefone;

/**
 * O que chega para salvar as fichas — os fichaSchema e fichaVendedorSchema do painel.
 *
 * O cônjuge (e, na ficha do comprador, o regime de bens) só existe para quem é
 * casado ou vive em união estável. Para os outros, mande o cônjuge nulo: o que
 * vier é descartado, e a ficha grava sem cônjuge (é o que se quer quando alguém
 * corrige "casado" para "solteiro").
 */
public final class FichaFormularios {

    private FichaFormularios() {
    }

    static boolean temConjuge(EstadoCivil e) {
        return e == EstadoCivil.casado || e == EstadoCivil.uniao_estavel;
    }

    // ------------------------------------------------------ ficha do comprador

    /** Tudo obrigatório, do comprador e do cônjuge: é o que o contrato usa. */
    public record FichaComprador(
            @NotNull(message = "Informe os dados do comprador") @Valid Comprador comprador,
            @Valid Pessoa conjuge
    ) {
        @AssertTrue(message = "Escolha o regime de bens")
        public boolean isRegimeEscolhido() {
            return comprador == null || !temConjuge(comprador.estadoCivil()) || comprador.regimeBens() != null;
        }

        @AssertTrue(message = "Casado ou união estável: preencha os dados do cônjuge")
        public boolean isConjugePreenchido() {
            return comprador == null || !temConjuge(comprador.estadoCivil()) || conjuge != null;
        }
    }

    public record Comprador(
            @NotBlank(message = "Nome do comprador é obrigatório") @Size(min = 3, message = "Nome muito curto") String nome,
            @NotBlank(message = "E-mail do comprador é obrigatório") @Email(message = "E-mail inválido") String email,
            @NotBlank(message = "Telefone do comprador é obrigatório") @Telefone(aceitaDdi = true) String telefone,
            @NotBlank(message = "CPF do comprador é obrigatório") @Cpf String cpf,
            @NotBlank(message = "RG do comprador é obrigatório") String rg,
            @NotBlank(message = "Órgão emissor é obrigatório") String rgEmissor,
            @NotBlank(message = "Endereço do comprador é obrigatório") String endereco,
            @NotBlank(message = "Profissão do comprador é obrigatória") String profissao,
            @NotNull(message = "Escolha o estado civil") EstadoCivil estadoCivil,
            RegimeBens regimeBens
    ) {
    }

    /** O cônjuge do comprador: os mesmos dados, todos obrigatórios. */
    public record Pessoa(
            @NotBlank(message = "Nome do cônjuge é obrigatório") @Size(min = 3, message = "Nome muito curto") String nome,
            @NotBlank(message = "E-mail do cônjuge é obrigatório") @Email(message = "E-mail inválido") String email,
            @NotBlank(message = "Telefone do cônjuge é obrigatório") @Telefone(aceitaDdi = true) String telefone,
            @NotBlank(message = "CPF do cônjuge é obrigatório") @Cpf String cpf,
            @NotBlank(message = "RG do cônjuge é obrigatório") String rg,
            @NotBlank(message = "Órgão emissor é obrigatório") String rgEmissor,
            @NotBlank(message = "Endereço do cônjuge é obrigatório") String endereco,
            @NotBlank(message = "Profissão do cônjuge é obrigatória") String profissao
    ) {
    }

    // ------------------------------------------------- ficha do vendedor PF

    /** Nome, e-mail, telefone e CPF obrigatórios; o resto é opcional (vendedor e cônjuge). */
    public record FichaVendedor(
            @NotNull(message = "Informe os dados do vendedor") @Valid Vendedor vendedor,
            @Valid PessoaVendedor conjuge,
            Banco banco
    ) {
        @AssertTrue(message = "Casado ou em união estável: preencha nome, e-mail, telefone e CPF do cônjuge")
        public boolean isConjugePreenchido() {
            return vendedor == null || !temConjuge(vendedor.estadoCivil()) || conjuge != null;
        }
    }

    public record Vendedor(
            @NotBlank(message = "Nome do vendedor é obrigatório") @Size(min = 3, message = "Nome muito curto") String nome,
            @NotBlank(message = "E-mail do vendedor é obrigatório") @Email(message = "E-mail inválido") String email,
            @NotBlank(message = "Telefone do vendedor é obrigatório") @Telefone(aceitaDdi = true) String telefone,
            @NotBlank(message = "CPF do vendedor é obrigatório") @Cpf String cpf,
            String rg,
            String endereco,
            String profissao,
            @NotNull(message = "Escolha o estado civil") EstadoCivil estadoCivil
    ) {
    }

    public record PessoaVendedor(
            @NotBlank(message = "Nome do cônjuge é obrigatório") @Size(min = 3, message = "Nome muito curto") String nome,
            @NotBlank(message = "E-mail do cônjuge é obrigatório") @Email(message = "E-mail inválido") String email,
            @NotBlank(message = "Telefone do cônjuge é obrigatório") @Telefone(aceitaDdi = true) String telefone,
            @NotBlank(message = "CPF do cônjuge é obrigatório") @Cpf String cpf,
            String rg,
            String endereco,
            String profissao
    ) {
    }

    /** Para onde vai o dinheiro do vendedor. Tudo opcional. */
    public record Banco(String banco, String agencia, String contaNumero, String chavePix) {
    }
}
