package online.trilha.api.infra.exception;

/**
 * Login recusado. A mensagem é sempre a mesma — e-mail inexistente, senha
 * errada, conta desativada ou sem senha — para não revelar quais e-mails
 * existem no sistema.
 */
public class CredenciaisInvalidasException extends RuntimeException {
    public CredenciaisInvalidasException() {
        super("E-mail ou senha incorretos.");
    }
}
