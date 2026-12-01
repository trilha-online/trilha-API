package online.trilha.api.conta;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Uma conta de acesso. A senha nunca sai daqui, nem o hash. Se a conta já tem
 * senha e se é a conta protegida são informações de administração: só o admin vê.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ContaDto(
        UUID id,
        ContaTipo tipo,
        String nome,
        String email,
        String telefone,
        boolean ativo,
        OffsetDateTime criadaEm,
        Boolean protegida,
        Boolean temSenha
) {

    static ContaDto de(Conta c, boolean admin) {
        return new ContaDto(c.getId(), c.getTipo(), c.getNome(), c.getEmail(), c.getTelefone(), c.isAtivo(),
                c.getCreatedAt(),
                admin ? c.isProtegido() : null,
                admin ? c.getSenhaHash() != null : null);
    }
}
