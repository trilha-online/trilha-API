package online.trilha.api.aviso;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.incorporadora.Incorporadora;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * O sino: cada um vê os avisos endereçados a ele, e o "lido" é por pessoa.
 * Cenário: dois admins da Trilha, vendedores A e B, o corretor P (vinculado à A),
 * e um aviso para cada destinatário — Trilha, incorporadora A, incorporadora B, P.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AvisoPermissaoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    @Autowired
    private AvisoLidoRepository lidos;

    private String tokenAdmin1, tokenAdmin2, tokenVendedorA, tokenVendedorB, tokenP;
    private Conta vendedorA;
    private Aviso daTrilha, daA, daB, deP;

    @BeforeAll
    void montarCenario() {
        Conta admin1 = cenario.conta(ContaTipo.trilha_admin);
        Conta admin2 = cenario.conta(ContaTipo.trilha_admin);
        vendedorA = cenario.conta(ContaTipo.incorporadora);
        Conta vendedorB = cenario.conta(ContaTipo.incorporadora);
        Conta contaP = cenario.conta(ContaTipo.parceiro);

        Incorporadora incA = cenario.incorporadora(vendedorA);
        Incorporadora incB = cenario.incorporadora(vendedorB);
        var p = cenario.corretor(contaP, incA);

        daTrilha = cenario.aviso(null, null);
        daA = cenario.aviso(incA, null);
        daB = cenario.aviso(incB, null);
        deP = cenario.aviso(null, p);

        tokenAdmin1 = cenario.token(admin1);
        tokenAdmin2 = cenario.token(admin2);
        tokenVendedorA = cenario.token(vendedorA);
        tokenVendedorB = cenario.token(vendedorB);
        tokenP = cenario.token(contaP);
    }

    @Test
    void adminVeSoOsAvisosDaTrilha() {
        String sino = sino(tokenAdmin1);

        assertThat(sino).contains(id(daTrilha));
        assertThat(sino).doesNotContain(id(daA), id(daB), id(deP));
    }

    @Test
    void vendedorVeSoOsDaIncorporadoraDele() {
        String sino = sino(tokenVendedorA);

        assertThat(sino).contains(id(daA));
        assertThat(sino).doesNotContain(id(daTrilha), id(daB), id(deP));
    }

    @Test
    void corretorVeSoOsDele() {
        String sino = sino(tokenP);

        assertThat(sino).contains(id(deP));
        assertThat(sino).doesNotContain(id(daTrilha), id(daA), id(daB));
    }

    @Test
    void oLidoEDeCadaPessoa() {
        ResponseEntity<String> resposta =
                postComToken("/api/v1/avisos/lidos", "{\"ids\":[\"" + daTrilha.getId() + "\"]}", tokenAdmin1);
        assertThat(resposta.getStatusCode().value()).isEqualTo(204);

        // Quem leu vê como lido; o outro admin, não.
        assertThat(lido(sino(tokenAdmin1), daTrilha)).isTrue();
        assertThat(lido(sino(tokenAdmin2), daTrilha)).isFalse();
    }

    @Test
    void naoMarcaComoLidoAvisoDeOutro() {
        postComToken("/api/v1/avisos/lidos", "{\"ids\":[\"" + daB.getId() + "\"]}", tokenVendedorA);

        assertThat(lidos.lidosPor(vendedorA.getId(), List.of(daB.getId()))).isEmpty();
        assertThat(lido(sino(tokenVendedorB), daB)).isFalse();
    }

    @Test
    void semCorpoMarcaTodosOsDoSino() {
        postComToken("/api/v1/avisos/lidos", null, tokenP);

        String sino = sino(tokenP);
        assertThat(sino).contains("\"naoLidos\":0");
        assertThat(lido(sino, deP)).isTrue();
    }

    // ---------------------------------------------------------------- apoio

    private String sino(String token) {
        ResponseEntity<String> resposta = getComToken("/api/v1/avisos", token);
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }

    /** Lê o "lido" do aviso informado dentro do JSON do sino. */
    private static boolean lido(String sino, Aviso aviso) {
        var achado = Pattern.compile("\"id\":\"" + aviso.getId() + "\"[^}]*\"lido\":(true|false)").matcher(sino);
        assertThat(achado.find()).as("aviso no sino").isTrue();
        return Boolean.parseBoolean(achado.group(1));
    }

    private static String id(Aviso a) {
        return a.getId().toString();
    }
}
