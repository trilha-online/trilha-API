package online.trilha.api.infra.armazenamento;

/** O armazenamento não está configurado ou não respondeu. Vira 503. */
public class ArmazenamentoIndisponivelException extends RuntimeException {
    public ArmazenamentoIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
