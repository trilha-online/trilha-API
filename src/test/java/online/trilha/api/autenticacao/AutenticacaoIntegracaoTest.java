package online.trilha.api.autenticacao;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaRepository;
import online.trilha.api.conta.ContaTipo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AutenticacaoIntegracaoTest extends BaseIntegracaoTest {

    private static final String SENHA = "Senha-Correta-123";

    @Autowired
    private ContaRepository contas;

    @Autowired
    private PasswordEncoder senhas;

    @Test
    void loginCertoDevolveTokenQueAbreRotaFechada() {
        Conta conta = criarConta(true);

        var login = entrar(conta.getEmail(), SENHA);
        assertThat(login.getStatusCode().value()).isEqualTo(200);
        String token = campo(login.getBody(), "token");
        assertThat(token).isNotBlank();

        var eu = getComToken("/api/v1/eu", token);
        assertThat(eu.getStatusCode().value()).isEqualTo(200);
        assertThat(eu.getBody()).contains(conta.getId().toString());
    }

    @Test
    void emailComMaiusculasDiferentesEntraDoMesmoJeito() {
        Conta conta = criarConta(true);

        var login = entrar(conta.getEmail().toUpperCase(), SENHA);

        assertThat(login.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void senhaErradaEEmailInexistenteRecebemAMesmaResposta() {
        Conta conta = criarConta(true);

        var senhaErrada = entrar(conta.getEmail(), "senha-errada");
        var emailInexistente = entrar("ninguem-" + UUID.randomUUID() + "@trilha.test", SENHA);

        assertThat(senhaErrada.getStatusCode().value()).isEqualTo(401);
        assertThat(emailInexistente.getStatusCode().value()).isEqualTo(401);
        // Mesma mensagem: a resposta não revela se o e-mail existe.
        assertThat(campo(senhaErrada.getBody(), "mensagem"))
                .isEqualTo(campo(emailInexistente.getBody(), "mensagem"))
                .isEqualTo("E-mail ou senha incorretos.");
    }

    @Test
    void contaDesativadaNaoEntra() {
        Conta conta = criarConta(false);

        assertThat(entrar(conta.getEmail(), SENHA).getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void contaDesativadaDepoisDoLoginPerdeOAcessoNaHora() {
        Conta conta = criarConta(true);
        String token = campo(entrar(conta.getEmail(), SENHA).getBody(), "token");

        conta.setAtivo(false);
        contas.saveAndFlush(conta);

        assertThat(getComToken("/api/v1/eu", token).getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void tokenEmitidoAntesDaTrocaDeSenhaDeixaDeValer() {
        Conta conta = criarConta(true);
        String token = campo(entrar(conta.getEmail(), SENHA).getBody(), "token");

        conta.setSenhaAlteradaEm(OffsetDateTime.now().plusMinutes(1));
        contas.saveAndFlush(conta);

        assertThat(getComToken("/api/v1/eu", token).getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void tokenAdulteradoOuAusenteNaoEntra() {
        assertThat(get("/api/v1/eu").getStatusCode().value()).isEqualTo(401);
        assertThat(getComToken("/api/v1/eu", "nao.e.um.token").getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void loginSemEmailEValidadoAntes() {
        var resposta = post("/api/v1/login", "{\"senha\":\"" + SENHA + "\"}");

        assertThat(resposta.getStatusCode().value()).isEqualTo(400);
        assertThat(resposta.getBody()).contains("Informe o e-mail.");
    }

    // ---------------------------------------------------------------- apoio

    private Conta criarConta(boolean ativa) {
        Conta conta = new Conta();
        conta.setTipo(ContaTipo.parceiro);
        conta.setNome("Corretor de Teste");
        conta.setEmail("login-" + UUID.randomUUID() + "@trilha.test");
        conta.setSenhaHash(senhas.encode(SENHA));
        conta.setAtivo(ativa);
        return contas.saveAndFlush(conta);
    }

    private org.springframework.http.ResponseEntity<String> entrar(String email, String senha) {
        return post("/api/v1/login", "{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}");
    }
}
