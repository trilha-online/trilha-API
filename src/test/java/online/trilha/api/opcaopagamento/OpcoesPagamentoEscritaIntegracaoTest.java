package online.trilha.api.opcaopagamento;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.incorporadora.Incorporadora;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A troca das opções de pagamento. Cenário: incorporadora A (vendedor A, com o
 * corretor P vinculado e o empreendimento A1), incorporadora B (vendedor B),
 * incorporadora C (só o admin mexe). A, B e C começam com uma opção padrão de 24 meses.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OpcoesPagamentoEscritaIntegracaoTest extends BaseIntegracaoTest {

    private static final String DUAS_OPCOES = """
            {"opcoes": [
              {"percentualEntrada": 20, "percentualAto": 0, "prazoMeses": 24},
              {"percentualEntrada": 30, "percentualAto": 10, "prazoMeses": 36}
            ], "percentualComissao": 5}
            """;

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA, tokenVendedorB, tokenP;
    private Incorporadora incA, incB, incC;
    private Empreendimento a1;

    @BeforeAll
    void montarCenario() {
        Conta admin = cenario.conta(ContaTipo.trilha_admin);
        Conta vendedorA = cenario.conta(ContaTipo.incorporadora);
        Conta vendedorB = cenario.conta(ContaTipo.incorporadora);
        Conta contaP = cenario.conta(ContaTipo.parceiro);

        incA = cenario.incorporadora(vendedorA);
        incB = cenario.incorporadora(vendedorB);
        incC = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        cenario.opcao(incA, 1);
        cenario.opcao(incB, 1);
        cenario.opcao(incC, 1);
        cenario.corretor(contaP, incA);
        a1 = cenario.empreendimento(incA, true);

        tokenAdmin = cenario.token(admin);
        tokenVendedorA = cenario.token(vendedorA);
        tokenVendedorB = cenario.token(vendedorB);
        tokenP = cenario.token(contaP);
    }

    @Test
    void vendedorTrocaOPadraoInteiroEAComissaoJunto() {
        ResponseEntity<String> resposta = putComToken(padrao(incA), DUAS_OPCOES, tokenVendedorA);

        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        String opcoes = ok(getComToken(padrao(incA), tokenVendedorA));
        assertThat(opcoes).contains("\"ordem\":1", "\"ordem\":2", "\"prazoMeses\":36");
        assertThat(contar(opcoes, "\"ordem\"")).isEqualTo(2);
        assertThat(ok(getComToken("/api/v1/incorporadoras/" + incA.getId(), tokenVendedorA)))
                .contains("\"percentualComissao\":5.00");
    }

    @Test
    void adminTrocaAsDeQualquerIncorporadora() {
        String json = "{\"opcoes\": [{\"percentualEntrada\": 15, \"prazoMeses\": 12}]}";

        assertThat(putComToken(padrao(incC), json, tokenAdmin).getStatusCode().value()).isEqualTo(200);
        assertThat(ok(getComToken(padrao(incC), tokenAdmin))).contains("\"prazoMeses\":12")
                .doesNotContain("\"prazoMeses\":24");
    }

    @Test
    void opcoesDoEmpreendimentoEListaVaziaVoltaAoPadrao() {
        String json = "{\"opcoes\": [{\"percentualEntrada\": 25, \"percentualAto\": 5, \"prazoMeses\": 18}]}";
        String caminho = "/api/v1/empreendimentos/" + a1.getId() + "/opcoes-pagamento";

        assertThat(putComToken(caminho, json, tokenVendedorA).getStatusCode().value()).isEqualTo(200);
        assertThat(ok(getComToken(padrao(incA), tokenVendedorA))).contains(a1.getId().toString());

        assertThat(putComToken(caminho, "{\"opcoes\": []}", tokenVendedorA).getStatusCode().value()).isEqualTo(200);
        assertThat(ok(getComToken(padrao(incA), tokenVendedorA))).doesNotContain(a1.getId().toString());
    }

    @Test
    void corretorQueEnxergaRecebe403EQuemNaoEnxergaRecebe404() {
        ResponseEntity<String> corretor = putComToken(padrao(incA), DUAS_OPCOES, tokenP);
        assertThat(corretor.getStatusCode().value()).isEqualTo(403);
        assertThat(corretor.getBody()).contains("permiss");

        assertThat(putComToken(padrao(incA), DUAS_OPCOES, tokenVendedorB).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void camposForaDaRegraDao400ComOCampo() {
        String prazoLongo = "{\"opcoes\": [{\"percentualEntrada\": 20, \"prazoMeses\": 40}]}";
        ResponseEntity<String> resposta = putComToken(padrao(incB), prazoLongo, tokenVendedorB);

        assertThat(resposta.getStatusCode().value()).isEqualTo(400);
        assertThat(resposta.getBody()).contains("prazoMeses");

        String cinco = "{\"opcoes\": [" + "{\"percentualEntrada\": 20, \"prazoMeses\": 24},".repeat(4)
                + "{\"percentualEntrada\": 20, \"prazoMeses\": 24}]}";
        assertThat(putComToken(padrao(incB), cinco, tokenVendedorB).getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void atoMaiorQueAEntradaDa422ENaoApagaNada() {
        String atoDemais = "{\"opcoes\": [{\"percentualEntrada\": 10, \"percentualAto\": 15, \"prazoMeses\": 24}]}";
        ResponseEntity<String> resposta = putComToken(padrao(incB), atoDemais, tokenVendedorB);

        assertThat(resposta.getStatusCode().value()).isEqualTo(422);
        // A opção de antes continua lá.
        String opcoes = ok(getComToken(padrao(incB), tokenVendedorB));
        assertThat(contar(opcoes, "\"ordem\"")).isEqualTo(1);
        assertThat(opcoes).contains("\"prazoMeses\":24");
    }

    @Test
    void comissaoNaoMudaPelasOpcoesDeUmEmpreendimento() {
        String json = "{\"opcoes\": [], \"percentualComissao\": 3}";
        ResponseEntity<String> resposta =
                putComToken("/api/v1/empreendimentos/" + a1.getId() + "/opcoes-pagamento", json, tokenVendedorA);

        assertThat(resposta.getStatusCode().value()).isEqualTo(422);
    }

    // ---------------------------------------------------------------- apoio

    private static String padrao(Incorporadora i) {
        return "/api/v1/incorporadoras/" + i.getId() + "/opcoes-pagamento";
    }

    private static int contar(String texto, String trecho) {
        return texto.split(java.util.regex.Pattern.quote(trecho), -1).length - 1;
    }

    private static String ok(ResponseEntity<String> resposta) {
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }
}
