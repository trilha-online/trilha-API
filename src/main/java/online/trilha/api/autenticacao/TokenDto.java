package online.trilha.api.autenticacao;

import online.trilha.api.conta.ContaTipo;

import java.time.Instant;
import java.util.UUID;

/** Resposta do login: o token e o resumo de quem entrou. */
public record TokenDto(String token, String tipo, Instant expiraEm, ContaResumo conta) {

    public record ContaResumo(UUID id, String nome, ContaTipo tipo) {
    }
}
