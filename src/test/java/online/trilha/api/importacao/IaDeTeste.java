package online.trilha.api.importacao;

import online.trilha.api.infra.ia.ClienteDeIa;
import online.trilha.api.infra.ia.IaOcupadaException;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * A IA de mentira dos testes automáticos: no lugar do Gemini, devolve a
 * resposta que o teste preparou e guarda a pergunta que recebeu. Assim os
 * testes não dependem da internet nem gastam chamada.
 */
@Component
@Primary
public class IaDeTeste implements ClienteDeIa {

    private volatile String resposta = "{\"unidades\": []}";
    private volatile boolean ocupada = false;
    private final List<List<Parte>> perguntas = new ArrayList<>();

    /** A próxima chamada devolve este texto. */
    public void responder(String texto) {
        this.resposta = texto;
        this.ocupada = false;
    }

    /** A próxima chamada falha como se todos os modelos estivessem congestionados. */
    public void ficarOcupada() {
        this.ocupada = true;
    }

    /** O texto da última pergunta recebida (as partes de texto juntas). */
    public synchronized String ultimaPergunta() {
        if (perguntas.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (Parte p : perguntas.getLast()) {
            if (p instanceof Texto t) sb.append(t.texto());
            if (p instanceof Documento d) sb.append("[documento ").append(d.tipoMime()).append("]");
        }
        return sb.toString();
    }

    @Override
    public synchronized String perguntar(List<Parte> partes) {
        perguntas.add(partes);
        if (ocupada) throw new IaOcupadaException("modelo-teste → 429: high demand");
        return resposta;
    }
}
