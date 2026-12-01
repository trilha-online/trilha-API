package online.trilha.api.ficha;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.proposta.Proposta;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Quem lê as fichas do comprador e do vendedor. Cenário, na incorporadora A,
 * com o corretor principal P e o Parceiro Trilha X dividindo a comissão:
 *
 *   Negócio F, em fechamento: com as duas fichas preenchidas
 *   Negócio T, em trilha: com a ficha do comprador
 *   Negócio V, em fechamento: sem nenhuma ficha
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FichaPermissaoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA, tokenVendedorB, tokenPrincipal, tokenDivide;
    private Negocio negF, negT, negV;
    private FichaQualificacao fichaF, fichaT;
    private FichaVendedor fichaVendedorF;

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

        negF = negocioDividido(a1, p, x);
        negT = cenario.emTrilha(negocioDividido(a1, p, x));
        negV = negocioDividido(a1, p, x);

        fichaF = cenario.fichaComprador(negF);
        fichaVendedorF = cenario.fichaVendedor(negF);
        fichaT = cenario.fichaComprador(negT);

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

    @Test
    void adminLeAsDuasFichas() {
        assertThat(ok(comprador(negF, tokenAdmin))).contains(fichaF.getRg());
        assertThat(ok(vendedor(negF, tokenAdmin))).contains(fichaVendedorF.getChavePix());
    }

    @Test
    void principalNoFechamentoLeAFichaDoCompradorENaoADoVendedor() {
        assertThat(ok(comprador(negF, tokenPrincipal))).contains(fichaF.getRg(), fichaF.getCpf());
        assertThat(status(vendedor(negF, tokenPrincipal))).isEqualTo(404);
    }

    @Test
    void quemDivideNaoLeNenhumaFicha() {
        assertThat(status(comprador(negF, tokenDivide))).isEqualTo(404);
        assertThat(status(vendedor(negF, tokenDivide))).isEqualTo(404);
    }

    @Test
    void vendedorLeASuaFichaENuncaADoComprador() {
        assertThat(ok(vendedor(negF, tokenVendedorA))).contains(fichaVendedorF.getChavePix());
        assertThat(status(comprador(negF, tokenVendedorA))).isEqualTo(404);
    }

    @Test
    void naTrilhaOPrincipalNaoLeMaisAFichaDoComprador() {
        assertThat(status(comprador(negT, tokenPrincipal))).isEqualTo(404);
        assertThat(ok(comprador(negT, tokenAdmin))).contains(fichaT.getRg());
    }

    @Test
    void fichaAindaNaoPreenchidaDa404ComAviso() {
        ResponseEntity<String> resposta = comprador(negV, tokenPrincipal);

        assertThat(status(resposta)).isEqualTo(404);
        assertThat(resposta.getBody()).contains("preenchida");
    }

    @Test
    void negocioDeOutraIncorporadoraDa404() {
        assertThat(status(vendedor(negF, tokenVendedorB))).isEqualTo(404);
        assertThat(status(comprador(negF, tokenVendedorB))).isEqualTo(404);
    }

    // ---------------------------------------------------------------- apoio

    private ResponseEntity<String> comprador(Negocio n, String token) {
        return getComToken("/api/v1/negocios/" + n.getId() + "/ficha-comprador", token);
    }

    private ResponseEntity<String> vendedor(Negocio n, String token) {
        return getComToken("/api/v1/negocios/" + n.getId() + "/ficha-vendedor", token);
    }

    private static String ok(ResponseEntity<String> resposta) {
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }

    private static int status(ResponseEntity<String> resposta) {
        return resposta.getStatusCode().value();
    }
}
