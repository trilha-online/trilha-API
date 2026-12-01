package online.trilha.api.conta;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.incorporadora.Incorporadora;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Quem vê quais contas. Cenário: admin; vendedor A com o corretor P vinculado;
 * vendedor B com o corretor Q vinculado; Parceiro Trilha X, sem vínculo.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ContaPermissaoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    private Conta admin, vendedorA, vendedorB, contaP, contaQ, contaX;
    private String tokenAdmin, tokenVendedorA, tokenP, tokenX;

    @BeforeAll
    void montarCenario() {
        admin = cenario.conta(ContaTipo.trilha_admin);
        vendedorA = cenario.conta(ContaTipo.incorporadora);
        vendedorB = cenario.conta(ContaTipo.incorporadora);
        contaP = cenario.conta(ContaTipo.parceiro);
        contaQ = cenario.conta(ContaTipo.parceiro);
        contaX = cenario.conta(ContaTipo.parceiro);

        Incorporadora incA = cenario.incorporadora(vendedorA);
        Incorporadora incB = cenario.incorporadora(vendedorB);
        cenario.corretor(contaP, incA);
        cenario.corretor(contaQ, incB);
        cenario.corretor(contaX, null);

        tokenAdmin = cenario.token(admin);
        tokenVendedorA = cenario.token(vendedorA);
        tokenP = cenario.token(contaP);
        tokenX = cenario.token(contaX);
    }

    @Test
    void adminVeTodasComOsDadosDeAdministracao() {
        String contas = ok(getComToken("/api/v1/contas", tokenAdmin));

        assertThat(contas).contains(id(vendedorA), id(vendedorB), id(contaP), id(contaQ), id(contaX),
                "\"protegida\"", "\"temSenha\"");
    }

    @Test
    void vendedorVeAPropriaEAsDosCorretoresDele() {
        String contas = ok(getComToken("/api/v1/contas", tokenVendedorA));

        assertThat(contas).contains(id(vendedorA), id(contaP));
        assertThat(contas).doesNotContain(id(vendedorB), id(contaQ), id(contaX), id(admin),
                "\"protegida\"", "\"temSenha\"");
    }

    @Test
    void corretorVeSoAPropria() {
        assertThat(ok(getComToken("/api/v1/contas", tokenP)))
                .contains(id(contaP))
                .doesNotContain(id(vendedorA), id(contaQ), id(contaX));
        assertThat(ok(getComToken("/api/v1/contas", tokenX)))
                .contains(id(contaX))
                .doesNotContain(id(contaP));
    }

    @Test
    void contaDeOutroDa404() {
        assertThat(getComToken("/api/v1/contas/" + contaQ.getId(), tokenVendedorA).getStatusCode().value())
                .isEqualTo(404);
        assertThat(getComToken("/api/v1/contas/" + vendedorA.getId(), tokenP).getStatusCode().value())
                .isEqualTo(404);
    }

    @Test
    void aSenhaNuncaSai() {
        String contas = ok(getComToken("/api/v1/contas", tokenAdmin));

        assertThat(contas).doesNotContain("senhaHash", "senha_hash");
    }

    // ---------------------------------------------------------------- apoio

    private static String id(Conta c) {
        return c.getId().toString();
    }

    private static String ok(ResponseEntity<String> resposta) {
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }
}
