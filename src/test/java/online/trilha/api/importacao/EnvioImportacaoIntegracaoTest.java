package online.trilha.api.importacao;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.incorporadora.Incorporadora;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;

import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/** O envio do arquivo para a IA ler, com a IA de mentira (IaDeTeste) no lugar do Gemini. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EnvioImportacaoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    @Autowired
    private IaDeTeste ia;

    private String tokenAdmin, tokenVendedor;
    private Incorporadora incorporadora;

    @BeforeAll
    void montarCenario() {
        var vendedor = cenario.conta(ContaTipo.incorporadora);
        incorporadora = cenario.incorporadora(vendedor);
        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
        tokenVendedor = cenario.token(vendedor);
    }

    @Test
    void pdfLidoViraLinhasDeConferenciaComAlertas() {
        ia.responder("""
                ```json
                {"empreendimento": "Residencial Sol", "endereco": "Rua A, 1", "unidades": [
                  {"identificacao": "Ap. 101", "tipologia": "2D", "valor": 566600.00, "num_quartos": 2},
                  {"identificacao": "Ap. 102", "tipologia": "2D", "valor": "620.000,00"},
                  {"identificacao": "ap. 101", "tipologia": "2D", "valor": 30000},
                  {"identificacao": "Ap. 103", "tipologia": "2D", "valor": null}
                ]}
                ```""");

        ResponseEntity<String> resposta = enviar(tokenAdmin, "tabela.pdf", "application/pdf", "%PDF-1.4".getBytes());

        assertThat(resposta.getStatusCode().value()).isEqualTo(201);
        assertThat(resposta.getBody()).contains("\"status\":\"aguardando_revisao\"",
                "\"empreendimentoDetectado\":\"Residencial Sol\"",
                "\"valor\":566600.00", "\"valor\":620000.00",
                "repetida no arquivo", "fora da faixa esperada");
        // Sem preço não vira linha.
        assertThat(resposta.getBody()).doesNotContain("Ap. 103");
        // PDF vai inteiro para a IA, junto com o prompt.
        assertThat(ia.ultimaPergunta()).contains("[documento application/pdf]", "DISPONÍVEIS para venda");
    }

    @Test
    void planilhaViraTabelaEmTextoParaAIa() throws Exception {
        ia.responder("{\"unidades\": [{\"identificacao\": \"Apto 201\", \"valor\": 480000}]}");
        ByteArrayOutputStream xlsx = new ByteArrayOutputStream();
        try (XSSFWorkbook pasta = new XSSFWorkbook()) {
            var planilha = pasta.createSheet("Estoque");
            var titulo = planilha.createRow(0);
            titulo.createCell(0).setCellValue("Unidade");
            titulo.createCell(1).setCellValue("Preço");
            var linha = planilha.createRow(1);
            linha.createCell(0).setCellValue("Apto 201");
            linha.createCell(1).setCellValue(480000);
            pasta.write(xlsx);
        }

        ResponseEntity<String> resposta = enviar(tokenAdmin, "estoque.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx.toByteArray());

        assertThat(resposta.getStatusCode().value()).isEqualTo(201);
        assertThat(ia.ultimaPergunta()).contains("--- planilha: Estoque ---", "Unidade | Preço", "Apto 201 | 480000");
    }

    @Test
    void iaCongestionadaFicaRegistradaComoOcupada() {
        ia.ficarOcupada();

        ResponseEntity<String> resposta = enviar(tokenAdmin, "tabela.pdf", "application/pdf", "%PDF".getBytes());

        assertThat(resposta.getStatusCode().value()).isEqualTo(201);
        assertThat(resposta.getBody()).contains("\"status\":\"erro\"", "OCUPADA|");
    }

    @Test
    void arquivoSemNenhumaUnidadeComPrecoFicaComErro() {
        ia.responder("{\"unidades\": [{\"identificacao\": \"Ap. 1\", \"valor\": null}]}");

        assertThat(enviar(tokenAdmin, "tabela.pdf", "application/pdf", "%PDF".getBytes()).getBody())
                .contains("\"status\":\"erro\"", "nenhuma unidade com pre");
    }

    @Test
    void soOAdminEnviaEArquivoVazioEhRecusado() {
        assertThat(enviar(tokenVendedor, "tabela.pdf", "application/pdf", "%PDF".getBytes())
                .getStatusCode().value()).isEqualTo(403);
        assertThat(enviar(tokenAdmin, "vazio.pdf", "application/pdf", new byte[0])
                .getStatusCode().value()).isEqualTo(422);
    }

    // ---------------------------------------------------------------- apoio

    private ResponseEntity<String> enviar(String token, String nome, String tipo, byte[] conteudo) {
        var arquivo = new ByteArrayResource(conteudo) {
            @Override
            public String getFilename() {
                return nome;
            }
        };
        var corpo = new LinkedMultiValueMap<String, Object>();
        corpo.add("incorporadoraId", incorporadora.getId().toString());
        corpo.add("arquivo", new org.springframework.http.HttpEntity<>(arquivo,
                headersDe(tipo)));
        return api.post().uri("/api/v1/importacoes")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(corpo)
                .retrieve().toEntity(String.class);
    }

    private static org.springframework.http.HttpHeaders headersDe(String tipo) {
        var headers = new org.springframework.http.HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(tipo));
        return headers;
    }
}
