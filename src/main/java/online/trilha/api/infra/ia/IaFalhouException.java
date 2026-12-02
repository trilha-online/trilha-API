package online.trilha.api.infra.ia;

/** A IA recusou a requisição, não respondeu ou respondeu fora do formato. */
public class IaFalhouException extends RuntimeException {
    public IaFalhouException(String mensagem) {
        super(mensagem);
    }
}
