package online.trilha.api.incorporadora;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.parceiro.Parceiro;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Quem enxerga quais incorporadoras, corretores e opções de pagamento — e com
 * quanto detalhe. Cenário:
 *
 *   Incorporadora A (vendedor A), com 1 opção de pagamento · Incorporadora B, com 1 opção
 *   Corretor vinculado à A
 *   Parceiro Trilha X, principal de uma proposta num imóvel da B
 *   Parceiro Trilha Y, principal de uma proposta num imóvel da A
 *   Admin
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CadastrosPermissaoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA, tokenCorretorDaA, tokenTrilhaX;
    private Incorporadora incA, incB;
    private Parceiro corretorDaA, trilhaX, trilhaY;

    @BeforeAll
    void montarCenario() {
        Conta admin = cenario.conta(ContaTipo.trilha_admin);
        Conta vendedorA = cenario.conta(ContaTipo.incorporadora);
        Conta contaCorretorDaA = cenario.conta(ContaTipo.parceiro);
        Conta contaTrilhaX = cenario.conta(ContaTipo.parceiro);
        Conta contaTrilhaY = cenario.conta(ContaTipo.parceiro);

        incA = cenario.incorporadora(vendedorA);
        incB = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        cenario.opcao(incA, 1);
        cenario.opcao(incB, 1);

        corretorDaA = cenario.corretor(contaCorretorDaA, incA);
        trilhaX = cenario.corretor(contaTrilhaX, null);
        trilhaY = cenario.corretor(contaTrilhaY, null);

        Empreendimento a1 = cenario.empreendimento(incA, true);
        Empreendimento b1 = cenario.empreendimento(incB, true);
        cenario.proposta(cenario.imovel(b1, ImovelStatus.em_negociacao), trilhaX);
        cenario.proposta(cenario.imovel(a1, ImovelStatus.em_negociacao), trilhaY);

        tokenAdmin = cenario.token(admin);
        tokenVendedorA = cenario.token(vendedorA);
        tokenCorretorDaA = cenario.token(contaCorretorDaA);
        tokenTrilhaX = cenario.token(contaTrilhaX);
    }

    // ---------------------------------------------------------------- incorporadoras

    @Test
    void adminVeTodasAsIncorporadorasComDadosCompletos() {
        String lista = ok(getComToken("/api/v1/incorporadoras", tokenAdmin));

        assertThat(lista).contains(incA.getId().toString(), incB.getId().toString(), incA.getChavePix());
    }

    @Test
    void vendedorVeSoAPropriaComDadosCompletos() {
        String lista = ok(getComToken("/api/v1/incorporadoras", tokenVendedorA));

        assertThat(lista).contains(incA.getId().toString(), incA.getChavePix(), incA.getRespCpf());
        assertThat(lista).doesNotContain(incB.getId().toString());
    }

    @Test
    void corretorVinculadoVeAIncorporadoraDeleSoEmResumo() {
        String lista = ok(getComToken("/api/v1/incorporadoras", tokenCorretorDaA));

        assertThat(lista).contains(incA.getId().toString(), incA.getNome());
        assertThat(lista).doesNotContain(incA.getChavePix(), incA.getRespCpf(), incA.getCnpj());
        assertThat(lista).doesNotContain(incB.getId().toString());
    }

    @Test
    void parceiroTrilhaVeAIncorporadoraDaSuaPropostaSoEmResumo() {
        String lista = ok(getComToken("/api/v1/incorporadoras", tokenTrilhaX));

        assertThat(lista).contains(incB.getId().toString());
        assertThat(lista).doesNotContain(incB.getChavePix(), incA.getId().toString());
    }

    @Test
    void incorporadoraDeOutroDa404() {
        assertThat(getComToken("/api/v1/incorporadoras/" + incB.getId(), tokenVendedorA)
                .getStatusCode().value()).isEqualTo(404);
    }

    // ---------------------------------------------------------------- corretores

    @Test
    void vendedorVeOsVinculadosCompletosEQuemAtendeSuasPropostasEmResumo() {
        String lista = ok(getComToken("/api/v1/corretores", tokenVendedorA));

        // Vinculado a ele: completo.
        assertThat(lista).contains(corretorDaA.getId().toString(), corretorDaA.getChavePix());
        // Parceiro Trilha que tem proposta na A: aparece, mas sem documento nem Pix.
        assertThat(lista).contains(trilhaY.getId().toString(), trilhaY.getNome());
        assertThat(lista).doesNotContain(trilhaY.getChavePix(), trilhaY.getDocumento());
        // Parceiro Trilha que só atende a B: não aparece.
        assertThat(lista).doesNotContain(trilhaX.getId().toString());
    }

    @Test
    void corretorVeSoOProprioCadastroCompleto() {
        String lista = ok(getComToken("/api/v1/corretores", tokenTrilhaX));

        assertThat(lista).contains(trilhaX.getId().toString(), trilhaX.getChavePix());
        assertThat(lista).doesNotContain(trilhaY.getId().toString(), corretorDaA.getId().toString());
    }

    @Test
    void adminVeTodosOsCorretores() {
        String lista = ok(getComToken("/api/v1/corretores", tokenAdmin));

        assertThat(lista).contains(corretorDaA.getId().toString(), trilhaX.getId().toString(),
                trilhaY.getId().toString());
    }

    @Test
    void corretorDeOutroDa404() {
        assertThat(getComToken("/api/v1/corretores/" + trilhaY.getId(), tokenTrilhaX)
                .getStatusCode().value()).isEqualTo(404);
    }

    // ---------------------------------------------------------------- opções de pagamento

    @Test
    void vendedorECorretorVinculadoVeemAsOpcoesDaIncorporadora() {
        assertThat(ok(getComToken(opcoes(incA), tokenVendedorA))).contains("\"prazoMeses\":24");
        assertThat(ok(getComToken(opcoes(incA), tokenCorretorDaA))).contains("\"prazoMeses\":24");
    }

    @Test
    void parceiroTrilhaVeAIncorporadoraMasNaoAsOpcoes() {
        assertThat(ok(getComToken(opcoes(incB), tokenTrilhaX))).isEqualTo("[]");
    }

    @Test
    void opcoesDeIncorporadoraForaDoRecorteDao404() {
        assertThat(getComToken(opcoes(incB), tokenVendedorA).getStatusCode().value()).isEqualTo(404);
    }

    // ---------------------------------------------------------------- apoio

    private static String ok(org.springframework.http.ResponseEntity<String> resposta) {
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }

    private static String opcoes(Incorporadora i) {
        return "/api/v1/incorporadoras/" + i.getId() + "/opcoes-pagamento";
    }
}
