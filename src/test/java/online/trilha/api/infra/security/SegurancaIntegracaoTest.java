package online.trilha.api.infra.security;

import online.trilha.api.BaseIntegracaoTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SegurancaIntegracaoTest extends BaseIntegracaoTest {

    @Test
    void rotaQueNaoFoiLiberadaExigeLogin() {
        // Toda rota nasce fechada: sem token, 401 — e nunca a tela de login do Spring.
        var resposta = get("/api/v1/qualquer-coisa");

        assertThat(resposta.getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void swaggerFicaAbertoForaDaProducao() {
        var resposta = get("/v3/api-docs");

        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        assertThat(resposta.getBody()).contains("API da Trilha");
    }
}
