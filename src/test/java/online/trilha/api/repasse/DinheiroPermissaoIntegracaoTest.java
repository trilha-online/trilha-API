package online.trilha.api.repasse;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.parcela.Parcela;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.proposta.Proposta;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import static online.trilha.api.repasse.RepasseStatus.aguardando_pagamento;
import static online.trilha.api.repasse.RepasseStatus.concluido;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Quem vê as parcelas e os repasses. Cenário, na incorporadora A, com o
 * corretor principal P e o Parceiro Trilha X dividindo a comissão:
 *
 *   Negócio T, em trilha: parcela 1 paga e repassada, parcela 2 em aberto.
 *     Cada parcela: vendedor 5.500,00 · P 258,33 · X 191,67.
 *   Negócio F, em fechamento: o ato (parcela 0) já gerado.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DinheiroPermissaoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA, tokenVendedorB, tokenPrincipal, tokenDivide;
    private Negocio negT, negF;
    private Parcela parcela1;

    @BeforeAll
    void montarCenario() {
        Conta admin = cenario.conta(ContaTipo.trilha_admin);
        Conta vendedorA = cenario.conta(ContaTipo.incorporadora);
        Conta vendedorB = cenario.conta(ContaTipo.incorporadora);
        Conta contaP = cenario.conta(ContaTipo.parceiro);
        Conta contaX = cenario.conta(ContaTipo.parceiro);

        Incorporadora incA = cenario.incorporadora(vendedorA);
        cenario.incorporadora(vendedorB);
        Parceiro p = cenario.corretor(contaP, incA);
        Parceiro x = cenario.corretor(contaX, null);
        Empreendimento a1 = cenario.empreendimento(incA, true);

        negT = cenario.emTrilha(negocioDividido(a1, p, x));
        parcela1 = cenario.parcela(negT, 1, true);
        Parcela parcela2 = cenario.parcela(negT, 2, false);
        for (Parcela parcela : new Parcela[]{parcela1, parcela2}) {
            var status = parcela == parcela1 ? concluido : aguardando_pagamento;
            cenario.repasse(parcela, null, "5500.00", status);
            cenario.repasse(parcela, p, "258.33", status);
            cenario.repasse(parcela, x, "191.67", status);
        }

        negF = negocioDividido(a1, p, x);
        cenario.parcela(negF, 0, false);

        tokenAdmin = cenario.token(admin);
        tokenVendedorA = cenario.token(vendedorA);
        tokenVendedorB = cenario.token(vendedorB);
        tokenPrincipal = cenario.token(contaP);
        tokenDivide = cenario.token(contaX);
    }

    private Negocio negocioDividido(Empreendimento e, Parceiro principal, Parceiro divide) {
        Proposta prop = cenario.proposta(cenario.imovel(e, ImovelStatus.em_negociacao), principal);
        cenario.divideComissao(prop, divide);
        return cenario.negocio(prop);
    }

    // ---------------------------------------------------------------- parcelas

    @Test
    void adminVeAsParcelasComRateioECobranca() {
        String parcelas = ok(getComToken(parcelas(negT), tokenAdmin));

        assertThat(parcelas).contains("\"numero\":1", "\"numero\":2", "\"rateio\"", "\"trilha\":242.60",
                parcela1.getAsaasLink());
    }

    @Test
    void vendedorVeOBasicoSemRateioNemCobranca() {
        String parcelas = ok(getComToken(parcelas(negT), tokenVendedorA));

        assertThat(parcelas).contains("\"numero\":1", "\"status\":\"paga\"");
        assertThat(parcelas).doesNotContain("\"rateio\"", "242.60", parcela1.getAsaasLink(), "\"controle\"");
    }

    @Test
    void naTrilhaOsCorretoresVeemAParcelaEQuantoVaiParaQuem() {
        for (String token : new String[]{tokenPrincipal, tokenDivide}) {
            String parcelas = ok(getComToken(parcelas(negT), token));

            assertThat(parcelas).contains("\"numero\":2", "\"vendedor\":5500.00", "\"corretores\":450.00",
                    "\"trilha\":242.60");
            assertThat(parcelas).doesNotContain(parcela1.getAsaasLink(), "\"controle\"");
        }
    }

    @Test
    void noFechamentoOsCorretoresNaoVeemParcelas() {
        assertThat(ok(getComToken(parcelas(negF), tokenPrincipal))).isEqualTo("[]");
        assertThat(ok(getComToken(parcelas(negF), tokenAdmin))).contains("\"numero\":0");
    }

    // ---------------------------------------------------------------- repasses

    @Test
    void cadaCorretorVeSoOsSeusRepassesComAsSomas() {
        String principal = ok(getComToken(repasses(negT), tokenPrincipal));
        assertThat(principal).contains("\"total\":516.66", "\"recebido\":258.33", "\"aReceber\":258.33");
        assertThat(principal).doesNotContain("191.67", "5500.00");

        String divide = ok(getComToken(repasses(negT), tokenDivide));
        assertThat(divide).contains("\"total\":383.34", "\"recebido\":191.67", "\"aReceber\":191.67");
        assertThat(divide).doesNotContain("258.33", "5500.00");
    }

    @Test
    void vendedorVeSoOsRepassesDele() {
        String repasses = ok(getComToken(repasses(negT), tokenVendedorA));

        assertThat(repasses).contains("\"total\":11000.00", "\"recebido\":5500.00", "\"beneficiario\":\"vendedor\"");
        assertThat(repasses).doesNotContain("258.33", "191.67", "\"corretor\"");
    }

    @Test
    void adminVeTodosOsRepasses() {
        String repasses = ok(getComToken(repasses(negT), tokenAdmin));

        assertThat(repasses).contains("\"total\":11900.00", "5500.00", "258.33", "191.67", "\"tentativas\"");
    }

    @Test
    void dinheiroDeNegocioDeOutroDa404() {
        assertThat(status(getComToken(parcelas(negT), tokenVendedorB))).isEqualTo(404);
        assertThat(status(getComToken(repasses(negT), tokenVendedorB))).isEqualTo(404);
    }

    // ---------------------------------------------------------------- apoio

    private static String parcelas(Negocio n) {
        return "/api/v1/negocios/" + n.getId() + "/parcelas";
    }

    private static String repasses(Negocio n) {
        return "/api/v1/negocios/" + n.getId() + "/repasses";
    }

    private static String ok(ResponseEntity<String> resposta) {
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }

    private static int status(ResponseEntity<String> resposta) {
        return resposta.getStatusCode().value();
    }
}
