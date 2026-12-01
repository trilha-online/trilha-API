package online.trilha.api.infra.exception;

/**
 * Quem pede enxerga o recurso, mas não pode fazer esta alteração (HTTP 403).
 * Quem nem enxerga recebe 404 (RecursoNaoEncontradoException), como em toda a API.
 */
public class SemPermissaoException extends RuntimeException {
    public SemPermissaoException(String mensagem) {
        super(mensagem);
    }
}
