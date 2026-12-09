package online.trilha.api.infra.asaas;

/**
 * O Asaas recusou ou não respondeu. A mensagem já serve para mostrar à Trilha
 * (o Asaas descreve o erro em português). A chave nunca entra na mensagem.
 * Vira 502.
 *
 * O código HTTP importa no Pix: 4xx = o Asaas respondeu e recusou (certeza de
 * que nada foi criado); nulo ou 5xx = sem certeza (a rede caiu, o Asaas errou),
 * e aí uma pessoa precisa conferir no Asaas antes de tentar de novo.
 */
public class AsaasException extends RuntimeException {

    private final Integer status;

    public AsaasException(String mensagem) {
        this(mensagem, null);
    }

    public AsaasException(String mensagem, Integer status) {
        super(mensagem);
        this.status = status;
    }

    /** O Asaas respondeu e recusou: com certeza não criou nada. */
    public boolean recusaCerta() {
        return status != null && status >= 400 && status < 500;
    }
}
