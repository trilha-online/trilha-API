package online.trilha.api.importacao;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Conferência e aplicação de importações. Cada teste monta o próprio
 * empreendimento da incorporadora A, com:
 *   Apto 101 disponível (R$ 500 mil) · Apto 102 em negociação · Apto 103 disponível
 * e a importação lida com: Apto 101 = 520 mil · Apto 102 = 999.999 · Apto 104 = 610 mil.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ImportacaoIntegracaoTest extends BaseIntegracaoTest {

    private static final String BASE = "/api/v1/importacoes";

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA;
    private Incorporadora incA, incB;

    @BeforeAll
    void montarCenario() {
        var vendedorA = cenario.conta(ContaTipo.incorporadora);
        incA = cenario.incorporadora(vendedorA);
        incB = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
        tokenVendedorA = cenario.token(vendedorA);
    }

    private Empreendimento empreendimentoComEstoque() {
        Empreendimento e = cenario.empreendimento(incA, true);
        cenario.unidade(e, "Apto 101", ImovelStatus.disponivel, "500000");
        cenario.unidade(e, "Apto 102", ImovelStatus.em_negociacao, "600000");
        cenario.unidade(e, "Apto 103", ImovelStatus.disponivel, "550000");
        return e;
    }

    private Importacao importacaoPadrao() {
        return cenario.importacao(incA, "Apto 101=520000", "Apto 102=999999", "Apto 104=610000");
    }

    @Test
    void soOAdminImporta() {
        assertThat(getComToken(BASE, tokenVendedorA).getStatusCode().value()).isEqualTo(403);
    }

    @Test
    void depoisDeEscolherOEmpreendimentoAConferenciaMostraOPlano() {
        Empreendimento e = empreendimentoComEstoque();
        Importacao imp = importacaoPadrao();

        assertThat(ok(getComToken(BASE + "/" + imp.getId(), tokenAdmin))).doesNotContain("\"resumo\"");

        String conferencia = ok(putComToken(BASE + "/" + imp.getId() + "/empreendimento",
                "{\"empreendimentoId\": \"" + e.getId() + "\"}", tokenAdmin));
        assertThat(conferencia).contains(
                "\"resumo\":{\"criar\":1,\"atualizar\":1,\"ignorar\":1,\"indisponibilizar\":1}",
                "\"identificacao\":\"Apto 103\"");
    }

    @Test
    void aplicarCriaAtualizaIgnoraEIndisponibilizaNumaVezSo() {
        Empreendimento e = empreendimentoComEstoque();
        Importacao imp = importacaoPadrao();
        putComToken(BASE + "/" + imp.getId() + "/empreendimento", "{\"empreendimentoId\": \"" + e.getId() + "\"}", tokenAdmin);

        String aplicada = ok(postComToken(BASE + "/" + imp.getId() + "/aplicar", null, tokenAdmin));
        assertThat(aplicada).contains("\"criadas\":1", "\"atualizadas\":1", "\"indisponibilizadas\":1");

        String unidades = ok(getComToken("/api/v1/empreendimentos/" + e.getId() + "/imoveis", tokenAdmin));
        assertThat(unidade(unidades, "Apto 101")).contains("\"status\":\"disponivel\"", "520000");
        // Em negociação: a planilha não toca, nem no valor.
        assertThat(unidade(unidades, "Apto 102")).contains("\"status\":\"em_negociacao\"", "600000");
        assertThat(unidade(unidades, "Apto 103")).contains("\"status\":\"indisponivel\"");
        assertThat(unidade(unidades, "Apto 104")).contains("\"status\":\"disponivel\"", "610000");

        ResponseEntity<String> deNovo = postComToken(BASE + "/" + imp.getId() + "/aplicar", null, tokenAdmin);
        assertThat(deNovo.getStatusCode().value()).isEqualTo(422);
        assertThat(deNovo.getBody()).contains("aplicada");
    }

    @Test
    void naoVinculaEmpreendimentoDeOutraIncorporadora() {
        Empreendimento deB = cenario.empreendimento(incB, true);
        Importacao imp = importacaoPadrao();

        assertThat(putComToken(BASE + "/" + imp.getId() + "/empreendimento",
                "{\"empreendimentoId\": \"" + deB.getId() + "\"}", tokenAdmin).getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void linhaSemIdentificacaoBarraAteSerDesmarcada() {
        Empreendimento e = cenario.empreendimento(incA, true);
        Importacao imp = cenario.importacao(incA, "Apto 201=500000", "=480000");
        putComToken(BASE + "/" + imp.getId() + "/empreendimento", "{\"empreendimentoId\": \"" + e.getId() + "\"}", tokenAdmin);

        ResponseEntity<String> recusa = postComToken(BASE + "/" + imp.getId() + "/aplicar", null, tokenAdmin);
        assertThat(recusa.getStatusCode().value()).isEqualTo(422);
        assertThat(recusa.getBody()).contains("linha 2");

        String linhaId = idDaLinha(ok(getComToken(BASE + "/" + imp.getId(), tokenAdmin)), 1);
        assertThat(patchComToken(BASE + "/" + imp.getId() + "/linhas/" + linhaId, "{\"incluir\": false}", tokenAdmin)
                .getStatusCode().value()).isEqualTo(200);
        assertThat(ok(postComToken(BASE + "/" + imp.getId() + "/aplicar", null, tokenAdmin))).contains("\"criadas\":1");
    }

    @Test
    void unidadeRepetidaNoArquivoBarra() {
        Empreendimento e = cenario.empreendimento(incA, true);
        Importacao imp = cenario.importacao(incA, "Apto 301=500000", "apto 301=510000");
        putComToken(BASE + "/" + imp.getId() + "/empreendimento", "{\"empreendimentoId\": \"" + e.getId() + "\"}", tokenAdmin);

        ResponseEntity<String> recusa = postComToken(BASE + "/" + imp.getId() + "/aplicar", null, tokenAdmin);
        assertThat(recusa.getStatusCode().value()).isEqualTo(422);
        assertThat(recusa.getBody()).contains("mais de uma vez");
    }

    @Test
    void descartadaNaoPodeSerAplicada() {
        Importacao imp = importacaoPadrao();

        assertThat(ok(postComToken(BASE + "/" + imp.getId() + "/descartar", null, tokenAdmin)))
                .contains("\"status\":\"descartada\"");
        assertThat(postComToken(BASE + "/" + imp.getId() + "/aplicar", null, tokenAdmin).getStatusCode().value())
                .isEqualTo(422);
    }

    // ---------------------------------------------------------------- apoio

    /** O trecho do JSON da unidade com esta identificação. */
    private static String unidade(String lista, String identificacao) {
        var achado = Pattern.compile("\\{[^{}]*\"identificacao\":\"" + identificacao + "\"[^{}]*}").matcher(lista);
        assertThat(achado.find()).as(identificacao).isTrue();
        return achado.group();
    }

    /** O id da linha de ordem informada no JSON da conferência. */
    private static String idDaLinha(String conferencia, int ordem) {
        var achado = Pattern.compile("\"id\":\"([^\"]+)\",\"ordem\":" + ordem + ",").matcher(conferencia);
        assertThat(achado.find()).as("linha " + ordem).isTrue();
        return achado.group(1);
    }

    private static String ok(ResponseEntity<String> resposta) {
        assertThat(resposta.getStatusCode().value()).as(resposta.getBody()).isEqualTo(200);
        return resposta.getBody();
    }
}
