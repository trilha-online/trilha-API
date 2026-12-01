package online.trilha.api;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;

/**
 * Base de todos os testes de integração: a API sobe inteira numa porta
 * aleatória, ligada a um Postgres descartável (perfil "integracao"), e o
 * teste conversa com ela por HTTP de verdade — passando pela segurança,
 * pelos controllers e pelo banco, como o front vai passar.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integracao")
public abstract class BaseIntegracaoTest {

    // Porta aleatória escolhida pelo Spring ao subir a API do teste.
    @Value("${local.server.port}")
    private int porta;

    protected RestClient api;

    @BeforeEach
    void prepararCliente() {
        api = RestClient.builder()
                .baseUrl("http://localhost:" + porta)
                // Não lança exceção em 4xx/5xx: o teste quer ler o status e o corpo do erro.
                .defaultStatusHandler(status -> true, (requisicao, resposta) -> { })
                .build();
    }

    /** GET que devolve status e corpo em texto. */
    protected ResponseEntity<String> get(String caminho) {
        return api.get().uri(caminho).retrieve().toEntity(String.class);
    }

    /** GET com o token de login no cabeçalho, como o front vai mandar. */
    protected ResponseEntity<String> getComToken(String caminho, String token) {
        return api.get().uri(caminho)
                .header("Authorization", "Bearer " + token)
                .retrieve().toEntity(String.class);
    }

    /** POST com corpo JSON escrito à mão: o teste mostra exatamente o que o front envia. */
    protected ResponseEntity<String> post(String caminho, String json) {
        return api.post().uri(caminho)
                .contentType(MediaType.APPLICATION_JSON)
                .body(json)
                .retrieve().toEntity(String.class);
    }

    /** POST com o token de login. Corpo nulo = requisição sem corpo. */
    protected ResponseEntity<String> postComToken(String caminho, String json, String token) {
        var requisicao = api.post().uri(caminho).header("Authorization", "Bearer " + token);
        if (json != null) requisicao = requisicao.contentType(MediaType.APPLICATION_JSON).body(json);
        return requisicao.retrieve().toEntity(String.class);
    }

    /** PUT com corpo JSON e o token de login. */
    protected ResponseEntity<String> putComToken(String caminho, String json, String token) {
        return api.put().uri(caminho)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(json)
                .retrieve().toEntity(String.class);
    }

    /** PATCH com corpo JSON e o token de login. */
    protected ResponseEntity<String> patchComToken(String caminho, String json, String token) {
        return api.patch().uri(caminho)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(json)
                .retrieve().toEntity(String.class);
    }

    /** DELETE com o token de login. */
    protected ResponseEntity<String> deleteComToken(String caminho, String token) {
        return api.delete().uri(caminho)
                .header("Authorization", "Bearer " + token)
                .retrieve().toEntity(String.class);
    }

    /** Lê um campo de texto simples de uma resposta JSON. */
    protected static String campo(String json, String nome) {
        var achado = java.util.regex.Pattern.compile("\"" + nome + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return achado.find() ? achado.group(1) : null;
    }
}
