package online.trilha.api.negocio;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.comprador.Comprador;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.proposta.Proposta;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * O negócio aberto: o que cada um vê do comprador, da comissão e do link,
 * conforme o papel e a fase. Cenário, tudo na incorporadora A:
 *
 *   Corretor P (vinculado à A) é o principal e recebe 58,33/mês;
 *   Parceiro Trilha X divide a comissão e recebe 41,67/mês.
 *   Negócio F: em fechamento · Negócio T: em trilha · Negócio C: cancelado no fechamento
 *   Vendedor B, de outra incorporadora, não participa de nada.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class NegocioDetalheIntegracaoTest extends BaseIntegracaoTest {

    private static final String MENSAL_PRINCIPAL = "58.33";
    private static final String MENSAL_DIVIDE = "41.67";

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA, tokenVendedorB, tokenPrincipal, tokenDivide;
    private Negocio negF, negT, negC;
    private Comprador compradorF, compradorT;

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

        Proposta propF = propostaDividida(a1, p, x);
        Proposta propT = propostaDividida(a1, p, x);
        Proposta propC = propostaDividida(a1, p, x);
        compradorF = propF.getComprador();
        compradorT = propT.getComprador();

        negF = cenario.negocio(propF);
        negT = cenario.emTrilha(cenario.negocio(propT));
        negC = cenario.cancelar(cenario.negocio(propC), "Desistencia do comprador");

        tokenAdmin = cenario.token(admin);
        tokenVendedorA = cenario.token(vendedorA);
        tokenVendedorB = cenario.token(vendedorB);
        tokenPrincipal = cenario.token(contaP);
        tokenDivide = cenario.token(contaX);
    }

    private Proposta propostaDividida(Empreendimento e, Parceiro principal, Parceiro divide) {
        Proposta prop = cenario.proposta(cenario.imovel(e, ImovelStatus.em_negociacao), principal);
        cenario.comissao(prop, principal, true, new BigDecimal(MENSAL_PRINCIPAL));
        cenario.comissao(prop, divide, false, new BigDecimal(MENSAL_DIVIDE));
        return prop;
    }

    // ---------------------------------------------------------------- fechamento

    @Test
    void adminVeCompradorCompletoEADivisaoInteira() {
        String negocio = detalhe(negF, tokenAdmin);

        assertThat(negocio).contains("\"papel\":\"admin\"", "\"fase\":\"fechamento\"",
                compradorF.getCpf(), MENSAL_PRINCIPAL, MENSAL_DIVIDE, negF.getToken());
    }

    @Test
    void principalNoFechamentoVeCompradorCompletoESoASuaComissao() {
        String negocio = detalhe(negF, tokenPrincipal);

        assertThat(negocio).contains("\"papel\":\"corretor_principal\"",
                compradorF.getCpf(), compradorF.getEmail(), MENSAL_PRINCIPAL, negF.getToken());
        assertThat(negocio).doesNotContain(MENSAL_DIVIDE);
    }

    @Test
    void quemDivideNoFechamentoAcompanhaSemVerOComprador() {
        String negocio = detalhe(negF, tokenDivide);

        assertThat(negocio).contains("\"papel\":\"corretor\"", MENSAL_DIVIDE, negF.getToken());
        assertThat(negocio).doesNotContain(compradorF.getNome(), compradorF.getCpf(), MENSAL_PRINCIPAL);
    }

    @Test
    void vendedorNaoVeCompradorNemComissao() {
        String negocio = detalhe(negF, tokenVendedorA);

        assertThat(negocio).contains("\"papel\":\"vendedor\"", negF.getToken());
        assertThat(negocio).doesNotContain(compradorF.getNome(), compradorF.getCpf(),
                "\"comissao\"", "\"doSistemaAntigo\"");
    }

    // ---------------------------------------------------------------- trilha

    @Test
    void naTrilhaTodosOsCorretoresVeemSoONomeDoComprador() {
        for (String token : new String[]{tokenPrincipal, tokenDivide}) {
            String negocio = detalhe(negT, token);

            assertThat(negocio).contains("\"fase\":\"trilha\"", compradorT.getNome());
            assertThat(negocio).doesNotContain(compradorT.getCpf(), compradorT.getEmail(), compradorT.getTelefone());
        }
    }

    @Test
    void naTrilhaOAdminContinuaVendoOCompradorCompleto() {
        assertThat(detalhe(negT, tokenAdmin)).contains(compradorT.getCpf());
    }

    // ---------------------------------------------------------------- cancelado e fora do recorte

    @Test
    void negocioCanceladoMostraOMotivoESemLinkDoComprador() {
        String negocio = detalhe(negC, tokenVendedorA);

        assertThat(negocio).contains("\"cancelado\"", "Desistencia do comprador");
        assertThat(negocio).doesNotContain(negC.getToken(), "\"tokenAcompanhamento\"");
    }

    @Test
    void negocioDeOutraIncorporadoraDa404() {
        ResponseEntity<String> resposta = getComToken("/api/v1/negocios/" + negF.getId(), tokenVendedorB);

        assertThat(resposta.getStatusCode().value()).isEqualTo(404);
    }

    // ---------------------------------------------------------------- apoio

    private String detalhe(Negocio n, String token) {
        ResponseEntity<String> resposta = getComToken("/api/v1/negocios/" + n.getId(), token);
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }
}
