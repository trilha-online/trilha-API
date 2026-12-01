package online.trilha.api;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Value;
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
}
