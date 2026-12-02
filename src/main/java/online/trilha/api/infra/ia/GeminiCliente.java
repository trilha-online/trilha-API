package online.trilha.api.infra.ia;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.util.*;

/**
 * Chamada ao Gemini — o lib/ia/gemini.ts do painel.
 *
 * Formato (confirmado no painel com chamadas reais):
 *   POST /v1beta/interactions  { model, input: [ {type:"document"|"text", ...} ] }
 *   resposta: { steps: [ {type:"thought"}, {type:"model_output", content:[{text}]} ] }
 *
 * Os modelos vêm de GEMINI_MODELS, em ordem de preferência. O tier gratuito
 * congestiona com frequência, e costuma ser por modelo: tentar o próximo
 * resolve mais rápido do que insistir no mesmo.
 */
@Component
public class GeminiCliente implements ClienteDeIa {

    private static final String ENDERECO = "https://generativelanguage.googleapis.com/v1beta/interactions";
    private static final int TENTATIVAS_POR_MODELO = 2;

    private final String chave;
    private final List<String> modelos;
    private final JsonMapper json = JsonMapper.builder().build();
    private final RestClient http = RestClient.create();

    public GeminiCliente(@Value("${api.ia.gemini.chave:}") String chave,
                         @Value("${api.ia.gemini.modelos:gemini-3.8-flash}") String modelos) {
        this.chave = chave;
        this.modelos = Arrays.stream(modelos.split(",")).map(String::trim).filter(m -> !m.isEmpty()).toList();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Resposta(List<Passo> steps) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Passo(String type, List<Conteudo> content) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Conteudo(String text) {
    }

    private record Retorno(int status, String corpo) {
    }

    @Override
    public String perguntar(List<Parte> partes) {
        if (chave == null || chave.isBlank()) {
            throw new IaFalhouException("GEMINI_API_KEY não configurada.");
        }
        List<Map<String, Object>> entrada = partes.stream().map(GeminiCliente::paraJson).toList();

        String ultimoDetalhe = "";
        boolean todosOcupados = true;

        for (String modelo : modelos) {
            for (int tentativa = 1; tentativa <= TENTATIVAS_POR_MODELO; tentativa++) {
                Retorno retorno;
                try {
                    retorno = http.post().uri(ENDERECO)
                            .header("x-goog-api-key", chave)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(Map.of("model", modelo, "input", entrada))
                            .exchange((req, res) -> new Retorno(res.getStatusCode().value(),
                                    Objects.requireNonNullElse(res.bodyTo(String.class), "")));
                } catch (RuntimeException e) {
                    // Falha de rede: não é congestionamento; tenta o próximo modelo.
                    ultimoDetalhe = modelo + " → falha de rede: " + e.getMessage();
                    todosOcupados = false;
                    break;
                }

                if (retorno.status() >= 200 && retorno.status() < 300) {
                    return textoDa(retorno.corpo());
                }

                ultimoDetalhe = modelo + " → " + retorno.status() + ": "
                        + retorno.corpo().substring(0, Math.min(200, retorno.corpo().length()));
                boolean ocupado = retorno.status() == 429 || retorno.status() >= 500
                        || retorno.corpo().toLowerCase().matches("(?s).*(high demand|quota|rate limit|unavailable).*");
                if (!ocupado) {
                    // Erro de verdade (formato, permissão): não adianta insistir nem trocar.
                    throw new IaFalhouException("A IA recusou a requisição. " + ultimoDetalhe);
                }
                if (tentativa < TENTATIVAS_POR_MODELO) esperar(2500L * tentativa);
            }
            // Modelo congestionado: passa para o próximo da lista.
        }

        if (todosOcupados) throw new IaOcupadaException(ultimoDetalhe);
        throw new IaFalhouException("A IA não respondeu. " + ultimoDetalhe);
    }

    private String textoDa(String corpo) {
        Resposta resposta = json.readValue(corpo, Resposta.class);
        return Optional.ofNullable(resposta.steps()).orElse(List.of()).stream()
                .filter(p -> "model_output".equals(p.type()) && p.content() != null && !p.content().isEmpty())
                .map(p -> p.content().getFirst().text())
                .filter(t -> t != null && !t.isBlank())
                .findFirst()
                .orElseThrow(() -> new IaFalhouException("A IA respondeu, mas sem conteúdo de texto."));
    }

    private static Map<String, Object> paraJson(Parte parte) {
        return switch (parte) {
            case Texto t -> Map.of("type", "text", "text", t.texto());
            case Documento d -> Map.of("type", "document",
                    "data", Base64.getEncoder().encodeToString(d.conteudo()),
                    "mime_type", d.tipoMime());
        };
    }

    private static void esperar(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
