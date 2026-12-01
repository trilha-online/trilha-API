package online.trilha.api.status;

import online.trilha.api.BaseIntegracaoTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StatusIntegracaoTest extends BaseIntegracaoTest {

    @Test
    void rotaDeStatusEPublicaEDizQueEstaNoAr() {
        var resposta = get("/api/v1/status");

        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        assertThat(resposta.getBody()).contains("\"situacao\":\"no ar\"");
        assertThat(resposta.getBody()).contains("\"perfil\":\"integracao\"");
    }
}
