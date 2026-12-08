package online.trilha.api.infra.asaas;

/**
 * O Asaas recusou ou não respondeu. A mensagem já serve para mostrar à Trilha
 * (o Asaas descreve o erro em português). A chave nunca entra na mensagem.
 * Vira 502.
 */
public class AsaasException extends RuntimeException {
    public AsaasException(String mensagem) {
        super(mensagem);
    }
}
