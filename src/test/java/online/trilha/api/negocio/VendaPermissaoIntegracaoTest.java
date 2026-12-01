package online.trilha.api.negocio;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Quem enxerga quais propostas e negócios. Cenário:
 *
 *   Incorporadora A (vendedor A) · Incorporadora B (vendedor B)
 *   Proposta 1, imóvel da A: principal = corretor vinculado à A; divide a comissão = Parceiro Trilha X → virou negócio 1
 *   Proposta 2, imóvel da B: principal = Parceiro Trilha Y → virou negócio 2
 *   Proposta 3, imóvel da A: principal = Parceiro Trilha Y → continua só proposta
 *   Admin
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class VendaPermissaoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA, tokenVendedorB, tokenCorretorDaA, tokenTrilhaX, tokenTrilhaY;
    private Proposta prop1, prop2, prop3;
    private Negocio neg1, neg2;

    @BeforeAll
    void montarCenario() {
        Conta admin = cenario.conta(ContaTipo.trilha_admin);
        Conta vendedorA = cenario.conta(ContaTipo.incorporadora);
        Conta vendedorB = cenario.conta(ContaTipo.incorporadora);
        Conta contaCorretorDaA = cenario.conta(ContaTipo.parceiro);
        Conta contaTrilhaX = cenario.conta(ContaTipo.parceiro);
        Conta contaTrilhaY = cenario.conta(ContaTipo.parceiro);

        Incorporadora incA = cenario.incorporadora(vendedorA);
        Incorporadora incB = cenario.incorporadora(vendedorB);
        Parceiro corretorDaA = cenario.corretor(contaCorretorDaA, incA);
        Parceiro trilhaX = cenario.corretor(contaTrilhaX, null);
        Parceiro trilhaY = cenario.corretor(contaTrilhaY, null);

        Empreendimento a1 = cenario.empreendimento(incA, true);
        Empreendimento b1 = cenario.empreendimento(incB, true);

        prop1 = cenario.proposta(cenario.imovel(a1, ImovelStatus.em_negociacao), corretorDaA);
        cenario.divideComissao(prop1, trilhaX);
        prop2 = cenario.proposta(cenario.imovel(b1, ImovelStatus.em_negociacao), trilhaY);
        prop3 = cenario.proposta(cenario.imovel(a1, ImovelStatus.em_negociacao), trilhaY);

        neg1 = cenario.negocio(prop1);
        neg2 = cenario.negocio(prop2);

        tokenAdmin = cenario.token(admin);
        tokenVendedorA = cenario.token(vendedorA);
        tokenVendedorB = cenario.token(vendedorB);
        tokenCorretorDaA = cenario.token(contaCorretorDaA);
        tokenTrilhaX = cenario.token(contaTrilhaX);
        tokenTrilhaY = cenario.token(contaTrilhaY);
    }

    // ---------------------------------------------------------------- propostas

    @Test
    void adminVeTodasAsPropostas() {
        assertThat(ok(getComToken("/api/v1/propostas", tokenAdmin)))
                .contains(id(prop1), id(prop2), id(prop3));
    }

    @Test
    void vendedorNaoVePropostas() {
        assertThat(ok(getComToken("/api/v1/propostas", tokenVendedorA))).isEqualTo("[]");
        assertThat(status(getComToken("/api/v1/propostas/" + prop1.getId(), tokenVendedorA))).isEqualTo(404);
    }

    @Test
    void corretorPrincipalVeSoAsSuas() {
        String lista = ok(getComToken("/api/v1/propostas", tokenCorretorDaA));

        assertThat(lista).contains(id(prop1));
        assertThat(lista).doesNotContain(id(prop2), id(prop3));
    }

    @Test
    void quemDivideAComissaoVeAProposta() {
        String lista = ok(getComToken("/api/v1/propostas", tokenTrilhaX));

        assertThat(lista).contains(id(prop1));
        assertThat(lista).doesNotContain(id(prop2), id(prop3));
    }

    @Test
    void parceiroTrilhaVeTodasEmQueEPrincipal() {
        String lista = ok(getComToken("/api/v1/propostas", tokenTrilhaY));

        assertThat(lista).contains(id(prop2), id(prop3));
        assertThat(lista).doesNotContain(id(prop1));
    }

    @Test
    void propostaDeOutroDa404() {
        assertThat(status(getComToken("/api/v1/propostas/" + prop2.getId(), tokenTrilhaX))).isEqualTo(404);
    }

    @Test
    void propostaNaoTrazDadosDoComprador() {
        String lista = ok(getComToken("/api/v1/propostas", tokenAdmin));

        assertThat(lista).doesNotContain(prop1.getComprador().getCpf(), prop1.getComprador().getEmail());
    }

    // ---------------------------------------------------------------- negócios

    @Test
    void adminVeTodosOsNegocios() {
        assertThat(ok(getComToken("/api/v1/negocios", tokenAdmin))).contains(id(neg1), id(neg2));
    }

    @Test
    void vendedorVeSoOsNegociosDaSuaIncorporadora() {
        String listaA = ok(getComToken("/api/v1/negocios", tokenVendedorA));
        assertThat(listaA).contains(id(neg1));
        assertThat(listaA).doesNotContain(id(neg2));

        String listaB = ok(getComToken("/api/v1/negocios", tokenVendedorB));
        assertThat(listaB).contains(id(neg2));
        assertThat(listaB).doesNotContain(id(neg1));
    }

    @Test
    void corretorPrincipalEQuemDivideVeemONegocio() {
        String principal = ok(getComToken("/api/v1/negocios", tokenCorretorDaA));
        assertThat(principal).contains(id(neg1));
        assertThat(principal).doesNotContain(id(neg2));

        String divide = ok(getComToken("/api/v1/negocios", tokenTrilhaX));
        assertThat(divide).contains(id(neg1));
        assertThat(divide).doesNotContain(id(neg2));
    }

    @Test
    void parceiroTrilhaVeSoOsNegociosDele() {
        String lista = ok(getComToken("/api/v1/negocios", tokenTrilhaY));

        assertThat(lista).contains(id(neg2));
        assertThat(lista).doesNotContain(id(neg1));
    }

    @Test
    void negocioDeOutroDa404() {
        assertThat(status(getComToken("/api/v1/negocios/" + neg2.getId(), tokenVendedorA))).isEqualTo(404);
        assertThat(status(getComToken("/api/v1/negocios/" + neg2.getId(), tokenTrilhaX))).isEqualTo(404);
    }

    @Test
    void negocioNaoExpoeOLinkNemOsDadosDoComprador() {
        String detalhe = ok(getComToken("/api/v1/negocios/" + neg1.getId(), tokenVendedorA));

        // Identifica o negócio pelo código da proposta (PRP-0001...), numerado pelo banco.
        assertThat(prop1.getCodigo()).startsWith("PRP-");
        assertThat(detalhe).contains(prop1.getCodigo());
        assertThat(detalhe).doesNotContain(neg1.getToken(), prop1.getComprador().getCpf());
    }

    @Test
    void semLoginDa401() {
        assertThat(status(get("/api/v1/negocios"))).isEqualTo(401);
        assertThat(status(get("/api/v1/propostas"))).isEqualTo(401);
    }

    // ---------------------------------------------------------------- apoio

    private static String ok(ResponseEntity<String> resposta) {
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }

    private static int status(ResponseEntity<String> resposta) {
        return resposta.getStatusCode().value();
    }

    private static String id(Proposta p) {
        return p.getId().toString();
    }

    private static String id(Negocio n) {
        return n.getId().toString();
    }
}
