package online.trilha.api.infra.security;

import online.trilha.api.conta.ContaTipo;

import java.util.UUID;

/**
 * Quem está chamando a API, montado a partir do token a cada requisição.
 * Os controllers recebem com @AuthenticationPrincipal UsuarioLogado.
 */
public record UsuarioLogado(UUID id, String nome, ContaTipo tipo) {

    public boolean ehAdminTrilha() {
        return tipo == ContaTipo.trilha_admin;
    }
}
