package online.trilha.api.infra.ia;

/**
 * Congestionamento ou cota: a IA está indisponível, o arquivo está ok. É
 * separado do erro comum porque pede a reação oposta: "tente de novo em cinco
 * minutos", e não "cadastre à mão".
 */
public class IaOcupadaException extends RuntimeException {

    private final String detalhe;

    public IaOcupadaException(String detalhe) {
        super("A IA está congestionada no momento.");
        this.detalhe = detalhe;
    }

    public String getDetalhe() {
        return detalhe;
    }
}
