package online.trilha.api.repasse;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.Imovel;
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

import static online.trilha.api.repasse.RepasseStatus.concluido;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Quem vê os lotes de repasse (o Pix que sai para cada pessoa). Cenário: um
 * negócio em trilha da incorporadora A, parcela 1 paga e repassada em três
 * lotes — um para o vendedor A, um para o corretor P, um para o Parceiro Trilha X.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LotePermissaoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA, tokenVendedorB, tokenP, tokenX;
    private RepasseLote loteVendedor, loteP, loteX;
    private Imovel unidade;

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

        unidade = cenario.imovel(a1, ImovelStatus.em_negociacao);
        Proposta proposta = cenario.proposta(unidade, p);
        cenario.divideComissao(proposta, x);
        Negocio negocio = cenario.emTrilha(cenario.negocio(proposta));
        Parcela parcela = cenario.parcela(negocio, 1, true);

        loteVendedor = cenario.lote(incA, null, cenario.repasse(parcela, null, "5500.00", concluido));
        loteP = cenario.lote(null, p, cenario.repasse(parcela, p, "258.33", concluido));
        loteX = cenario.lote(null, x, cenario.repasse(parcela, x, "191.67", concluido));

        tokenAdmin = cenario.token(admin);
        tokenVendedorA = cenario.token(vendedorA);
        tokenVendedorB = cenario.token(vendedorB);
        tokenP = cenario.token(contaP);
        tokenX = cenario.token(contaX);
    }

    @Test
    void adminVeTodosOsLotesComOControle() {
        String lotes = ok(getComToken("/api/v1/repasses/lotes", tokenAdmin));

        assertThat(lotes).contains(id(loteVendedor), id(loteP), id(loteX), "\"tentativas\"");
    }

    @Test
    void vendedorVeSoOLoteDeleComAChave() {
        String lotes = ok(getComToken("/api/v1/repasses/lotes", tokenVendedorA));

        assertThat(lotes).contains(id(loteVendedor), loteVendedor.getChavePix());
        assertThat(lotes).doesNotContain(id(loteP), id(loteX), "\"tentativas\"");
    }

    @Test
    void cadaCorretorVeSoOProprioLote() {
        String deP = ok(getComToken("/api/v1/repasses/lotes", tokenP));
        assertThat(deP).contains(id(loteP), loteP.getChavePix());
        assertThat(deP).doesNotContain(id(loteVendedor), id(loteX));

        String deX = ok(getComToken("/api/v1/repasses/lotes", tokenX));
        assertThat(deX).contains(id(loteX));
        assertThat(deX).doesNotContain(id(loteVendedor), id(loteP));
    }

    @Test
    void oDetalheMostraDeQualParcelaEUnidadeVeioODinheiro() {
        String lote = ok(getComToken("/api/v1/repasses/lotes/" + loteP.getId(), tokenP));

        assertThat(lote).contains(unidade.getIdentificacao(), "\"parcela\":1", "258.33");
    }

    @Test
    void loteDeOutroDa404() {
        assertThat(status(getComToken("/api/v1/repasses/lotes/" + loteX.getId(), tokenP))).isEqualTo(404);
        assertThat(status(getComToken("/api/v1/repasses/lotes/" + loteVendedor.getId(), tokenVendedorB)))
                .isEqualTo(404);
    }

    @Test
    void vendedorSemLotesRecebeListaVazia() {
        assertThat(ok(getComToken("/api/v1/repasses/lotes", tokenVendedorB))).isEqualTo("[]");
    }

    // ---------------------------------------------------------------- apoio

    private static String id(RepasseLote l) {
        return l.getId().toString();
    }

    private static String ok(ResponseEntity<String> resposta) {
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }

    private static int status(ResponseEntity<String> resposta) {
        return resposta.getStatusCode().value();
    }
}
