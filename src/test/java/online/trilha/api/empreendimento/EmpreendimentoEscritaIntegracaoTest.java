package online.trilha.api.empreendimento;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraTipo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Cadastro de empreendimentos. Cenário: incorporadora A (vendedor A, corretor P
 * vinculado), incorporadora B (vendedor B), admin.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EmpreendimentoEscritaIntegracaoTest extends BaseIntegracaoTest {

    private static final String BASE = "/api/v1/empreendimentos";

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA, tokenVendedorB, tokenP, tokenProprietario;
    private Incorporadora incA, incB;

    @BeforeAll
    void montarCenario() {
        Conta admin = cenario.conta(ContaTipo.trilha_admin);
        Conta vendedorA = cenario.conta(ContaTipo.incorporadora);
        Conta vendedorB = cenario.conta(ContaTipo.incorporadora);
        Conta contaP = cenario.conta(ContaTipo.parceiro);
        incA = cenario.incorporadora(vendedorA);
        incB = cenario.incorporadora(vendedorB);
        cenario.corretor(contaP, incA);

        Conta proprietario = cenario.conta(ContaTipo.incorporadora);
        Incorporadora pf = cenario.incorporadora(proprietario);
        pf.setTipo(IncorporadoraTipo.proprietario_pf);
        cenario.salvar(pf);
        tokenProprietario = cenario.token(proprietario);

        tokenAdmin = cenario.token(admin);
        tokenVendedorA = cenario.token(vendedorA);
        tokenVendedorB = cenario.token(vendedorB);
        tokenP = cenario.token(contaP);
    }

    @Test
    void vendedorCriaParaAPropriaIncorporadora() {
        ResponseEntity<String> resposta = postComToken(BASE, "{\"nome\": \"Residencial Teste\"}", tokenVendedorA);

        assertThat(resposta.getStatusCode().value()).isEqualTo(201);
        assertThat(resposta.getBody()).contains(incA.getId().toString(), "Residencial Teste");
        assertThat(ok(getComToken(BASE + "/" + campo(resposta.getBody(), "id"), tokenVendedorA))).contains("Residencial Teste");
    }

    @Test
    void vendedorNaoCriaParaOutraIncorporadora() {
        String json = "{\"nome\": \"Alheio\", \"incorporadoraId\": \"" + incB.getId() + "\"}";

        assertThat(postComToken(BASE, json, tokenVendedorA).getStatusCode().value()).isEqualTo(403);
    }

    @Test
    void adminCriaParaQualquerIncorporadoraECorretorNaoCria() {
        String json = "{\"nome\": \"Da Trilha\", \"incorporadoraId\": \"" + incB.getId() + "\"}";

        assertThat(postComToken(BASE, json, tokenAdmin).getStatusCode().value()).isEqualTo(201);
        assertThat(postComToken(BASE, "{\"nome\": \"Do corretor\"}", tokenP).getStatusCode().value()).isEqualTo(403);
    }

    @Test
    void editarSoODonoEOAdmin() {
        Empreendimento e = cenario.empreendimento(incA, true);
        String json = "{\"nome\": \"Nome Novo\", \"endereco\": \"Rua Nova, 10\"}";

        assertThat(putComToken(BASE + "/" + e.getId(), json, tokenVendedorA).getStatusCode().value()).isEqualTo(200);
        assertThat(ok(getComToken(BASE + "/" + e.getId(), tokenVendedorA))).contains("Nome Novo", "Rua Nova, 10");
        // O corretor vinculado enxerga, mas não altera; o vendedor de outra nem enxerga.
        assertThat(putComToken(BASE + "/" + e.getId(), json, tokenP).getStatusCode().value()).isEqualTo(403);
        assertThat(putComToken(BASE + "/" + e.getId(), json, tokenVendedorB).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void soOAdminTiraDoArEDevolve() {
        Empreendimento e = cenario.empreendimento(incA, true);
        String caminho = BASE + "/" + e.getId() + "/ativo";

        assertThat(patchComToken(caminho, "{\"ativo\": false}", tokenVendedorA).getStatusCode().value()).isEqualTo(403);

        assertThat(patchComToken(caminho, "{\"ativo\": false}", tokenAdmin).getStatusCode().value()).isEqualTo(200);
        assertThat(ok(getComToken(BASE, tokenVendedorA))).doesNotContain(e.getId().toString());

        assertThat(patchComToken(caminho, "{\"ativo\": true}", tokenAdmin).getStatusCode().value()).isEqualTo(200);
        assertThat(ok(getComToken(BASE, tokenVendedorA))).contains(e.getId().toString());
    }

    @Test
    void excluirSemHistoricoLevaAsUnidadesJunto() {
        Empreendimento e = cenario.empreendimento(incA, true);
        cenario.imovel(e, ImovelStatus.disponivel);

        // A unidade vai junto pelo próprio banco (on delete cascade); sem isso, o delete falharia.
        assertThat(deleteComToken(BASE + "/" + e.getId(), tokenVendedorA).getStatusCode().value()).isEqualTo(204);
        assertThat(getComToken(BASE + "/" + e.getId(), tokenAdmin).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void naoExcluiEmpreendimentoComProposta() {
        Empreendimento e = cenario.empreendimento(incA, true);
        cenario.proposta(cenario.imovel(e, ImovelStatus.em_negociacao), null);

        ResponseEntity<String> resposta = deleteComToken(BASE + "/" + e.getId(), tokenAdmin);

        assertThat(resposta.getStatusCode().value()).isEqualTo(422);
        assertThat(resposta.getBody()).contains("1 proposta");
        assertThat(getComToken(BASE + "/" + e.getId(), tokenAdmin).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void proprietarioPfCriaOProprioLocalEReaproveitaOMesmoNome() {
        ResponseEntity<String> primeiro = postComToken(BASE, "{\"nome\": \"Edificio Sol\"}", tokenProprietario);
        assertThat(primeiro.getStatusCode().value()).isEqualTo(201);

        // Mesmo prédio, escrito diferente: o local é reaproveitado, não duplicado.
        ResponseEntity<String> segundo = postComToken(BASE, "{\"nome\": \"edificio sol\"}", tokenProprietario);
        assertThat(segundo.getStatusCode().value()).isEqualTo(200);
        assertThat(campo(segundo.getBody(), "id")).isEqualTo(campo(primeiro.getBody(), "id"));
    }

    @Test
    void nomeVazioDa400() {
        ResponseEntity<String> resposta = postComToken(BASE, "{\"nome\": \"\"}", tokenVendedorA);

        assertThat(resposta.getStatusCode().value()).isEqualTo(400);
        assertThat(resposta.getBody()).contains("nome");
    }

    private static String ok(ResponseEntity<String> resposta) {
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }
}
