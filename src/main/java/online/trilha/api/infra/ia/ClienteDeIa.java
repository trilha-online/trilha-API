package online.trilha.api.infra.ia;

import java.util.List;

/**
 * Todo contato com a IA passa por aqui. Trocar de fornecedor é escrever outra
 * implementação, sem mexer em quem usa. Nos testes automáticos entra uma IA de
 * mentira, para eles não dependerem da internet nem gastarem chamada.
 */
public interface ClienteDeIa {

    /** Uma parte da pergunta: texto ou um documento inteiro (PDF, imagem). */
    sealed interface Parte permits Texto, Documento {
    }

    record Texto(String texto) implements Parte {
    }

    record Documento(byte[] conteudo, String tipoMime) implements Parte {
    }

    /**
     * Manda a pergunta e devolve o texto da resposta.
     *
     * @throws IaOcupadaException quando todos os modelos estão congestionados (tentar mais tarde)
     * @throws IaFalhouException  quando a IA recusou ou não respondeu (o problema não é congestionamento)
     */
    String perguntar(List<Parte> partes);
}
