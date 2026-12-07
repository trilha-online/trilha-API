package online.trilha.api.checklist;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.infra.armazenamento.ArmazenamentoDeTeste;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.proposta.Proposta;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;

import java.time.LocalDate;

import static online.trilha.api.checklist.ChecklistAtor.*;
import static online.trilha.api.checklist.ChecklistStatus.*;
import static online.trilha.api.checklist.ChecklistTipo.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Os anexos do fechamento. Cada teste monta o próprio negócio da incorporadora A,
 * com corretor principal P e o Parceiro Trilha X dividindo a comissão.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ArquivoIntegracaoTest extends BaseIntegracaoTest {

    private static final byte[] PDF = "%PDF-1.4 teste".getBytes();

    @Autowired
    private CenarioDeAcesso cenario;
    @Autowired
    private ChecklistItemRepository tarefas;
    @Autowired
    private ArmazenamentoDeTeste armazenamento;

    private String tokenAdmin, tokenVendedorA, tokenVendedorB, tokenPrincipal, tokenDivide;
    private Parceiro p, x;
    private Empreendimento a1;

    @BeforeAll
    void montarCenario() {
        Conta vendedorA = cenario.conta(ContaTipo.incorporadora);
        Conta vendedorB = cenario.conta(ContaTipo.incorporadora);
        Conta contaP = cenario.conta(ContaTipo.parceiro);
        Conta contaX = cenario.conta(ContaTipo.parceiro);
        Incorporadora incA = cenario.incorporadora(vendedorA);
        cenario.incorporadora(vendedorB);
        p = cenario.corretor(contaP, incA);
        x = cenario.corretor(contaX, null);
        a1 = cenario.empreendimento(incA, true);

        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
        tokenVendedorA = cenario.token(vendedorA);
        tokenVendedorB = cenario.token(vendedorB);
        tokenPrincipal = cenario.token(contaP);
        tokenDivide = cenario.token(contaX);
    }

    @Test
    void oPrimeiroArquivoConcluiODocumentoEEstimaAValidade() {
        Negocio n = negocio();
        ChecklistItem certidao = cenario.tarefa(n, "Comprador", 1, "Certidao", parceiro, documento, false, pendente);
        certidao.setExigeValidade(true);
        tarefas.saveAndFlush(certidao);
        cenario.tarefa(n, "Contrato", 2, "Contrato", trilha, confirmacao, false, pendente);

        ResponseEntity<String> enviado = enviar(n, certidao, "Certidão negativa.pdf", "application/pdf", PDF, null, tokenPrincipal);

        assertThat(enviado.getStatusCode().value()).as(enviado.getBody()).isEqualTo(201);
        assertThat(enviado.getBody()).contains("\"pessoa\":\"comprador\"");
        ChecklistItem depois = tarefas.findById(certidao.getId()).orElseThrow();
        assertThat(depois.getStatus()).isEqualTo(concluido);
        assertThat(depois.getValidoAte()).isEqualTo(LocalDate.now().plusDays(30));
        assertThat(armazenamento.quantosEm(n.getId() + "/" + certidao.getId() + "/")).isEqualTo(1);
    }

    @Test
    void soPdfEImagemDeAte10Mb() {
        Negocio n = negocio();
        ChecklistItem rg = cenario.tarefa(n, "Comprador", 1, "RG", parceiro, documento, false, pendente);

        assertThat(enviar(n, rg, "virus.exe", "application/octet-stream", PDF, null, tokenPrincipal).getBody())
                .contains("PDF nem imagem");
        // O Windows não informa o tipo do HEIC: vale a extensão.
        assertThat(enviar(n, rg, "foto.HEIC", "application/octet-stream", PDF, null, tokenPrincipal)
                .getStatusCode().value()).isEqualTo(201);
        assertThat(enviar(n, rg, "grande.pdf", "application/pdf", new byte[11 * 1024 * 1024], null, tokenPrincipal)
                .getBody()).contains("passa de 10 MB");
    }

    @Test
    void quemAnexaEmQualTarefa() {
        Negocio n = negocio();
        ChecklistItem doCorretor = cenario.tarefa(n, "Comprador", 1, "RG", parceiro, documento, false, pendente);
        ChecklistItem confirmacaoDoCorretor = cenario.tarefa(n, "Comprador", 1, "Confirma", parceiro, confirmacao, false, pendente);
        ChecklistItem dispensada = cenario.tarefa(n, "Imovel", 1, "Vistoria", incorporadora, documento, false, nao_se_aplica);

        assertThat(status(enviar(n, doCorretor, "rg.pdf", "application/pdf", PDF, null, tokenVendedorA))).isEqualTo(403);
        assertThat(status(enviar(n, doCorretor, "rg.pdf", "application/pdf", PDF, null, tokenDivide))).isEqualTo(403);
        assertThat(status(enviar(n, doCorretor, "rg.pdf", "application/pdf", PDF, null, tokenVendedorB))).isEqualTo(404);
        assertThat(enviar(n, confirmacaoDoCorretor, "rg.pdf", "application/pdf", PDF, null, tokenPrincipal).getBody())
                .contains("recebe arquivos");
        assertThat(enviar(n, dispensada, "v.pdf", "application/pdf", PDF, null, tokenAdmin).getBody()).contains("dispensada");

        Negocio naTrilha = negocio();
        ChecklistItem daTrilha = cenario.tarefa(naTrilha, "Comprador", 1, "RG", parceiro, documento, false, pendente);
        cenario.emTrilha(naTrilha);
        assertThat(status(enviar(naTrilha, daTrilha, "rg.pdf", "application/pdf", PDF, null, tokenPrincipal))).isEqualTo(403);

        Negocio cancelado = negocio();
        ChecklistItem doCancelado = cenario.tarefa(cancelado, "Contrato", 1, "Minuta", trilha, documento, false, pendente);
        cenario.cancelar(cancelado, "Desistiu");
        assertThat(enviar(cancelado, doCancelado, "m.pdf", "application/pdf", PDF, null, tokenAdmin).getBody())
                .contains("cancelado");
    }

    @Test
    void deQuemEODocumento() {
        Negocio n = negocio();
        ChecklistItem doComprador = cenario.tarefa(n, "Comprador", 1, "RG", parceiro, documento, false, pendente);
        ChecklistItem doVendedor = cenario.tarefa(n, Fechamento.ETAPA_VENDEDOR, 1, "RG do vendedor",
                incorporadora, documento, false, pendente);
        ChecklistItem comum = cenario.tarefa(n, "Imovel", 1, "Matricula", incorporadora, documento, false, pendente);

        // Pessoa que não cabe na tarefa vira a pessoa padrão dela; fora das duas, não há pessoa.
        String doAdmin = enviar(n, doComprador, "a.pdf", "application/pdf", PDF, "vendedor", tokenAdmin).getBody();
        assertThat(trecho(doAdmin, "a.pdf")).contains("\"pessoa\":\"comprador\"");
        assertThat(enviar(n, doVendedor, "b.pdf", "application/pdf", PDF, "conjuge", tokenVendedorA).getBody())
                .contains("\"pessoa\":\"conjuge\"");
        String comPessoa = enviar(n, comum, "c.pdf", "application/pdf", PDF, "comprador", tokenVendedorA).getBody();
        String anexoComum = trecho(comPessoa, "c.pdf");
        assertThat(anexoComum).doesNotContain("pessoa");

        String id = idDoArquivo(doAdmin, "a.pdf");
        String marcado = patchComToken("/api/v1/arquivos/" + id + "/pessoa", "{\"pessoa\": \"conjuge\"}", tokenPrincipal)
                .getBody();
        assertThat(trecho(marcado, "a.pdf")).contains("\"pessoa\":\"conjuge\"");
    }

    @Test
    void removerOUltimoArquivoReabreODocumentoEApagaOObjeto() {
        Negocio n = negocio();
        ChecklistItem rg = cenario.tarefa(n, "Comprador", 1, "RG", parceiro, documento, false, pendente);
        String checklist = enviar(n, rg, "rg.pdf", "application/pdf", PDF, null, tokenPrincipal).getBody();
        String id = idDoArquivo(checklist, "rg.pdf");

        assertThat(status(deleteComToken("/api/v1/arquivos/" + id, tokenVendedorA))).isEqualTo(404);
        assertThat(status(deleteComToken("/api/v1/arquivos/" + id, tokenPrincipal))).isEqualTo(200);

        assertThat(tarefas.findById(rg.getId()).orElseThrow().getStatus()).isEqualTo(pendente);
        assertThat(armazenamento.quantosEm(n.getId() + "/" + rg.getId() + "/")).isZero();
    }

    @Test
    void abrirConfereAPermissaoACadaPedido() {
        Negocio n = negocio();
        ChecklistItem doComprador = cenario.tarefa(n, "Comprador", 1, "RG", parceiro, documento, false, pendente);
        ChecklistItem matricula = cenario.tarefa(n, "Imovel", 1, "Matricula", incorporadora, documento, false, pendente);
        ChecklistItem contrato = cenario.tarefa(n, "Contrato", 2, Fechamento.CONTRATO_ASSINADO, trilha, documento, false, pendente);
        String rg = idDoArquivo(enviar(n, doComprador, "rg.pdf", "application/pdf", PDF, null, tokenPrincipal).getBody(), "rg.pdf");
        String mat = idDoArquivo(enviar(n, matricula, "mat.pdf", "application/pdf", PDF, null, tokenVendedorA).getBody(), "mat.pdf");
        String assinado = idDoArquivo(enviar(n, contrato, "contrato.pdf", "application/pdf", PDF, null, tokenAdmin).getBody(), "contrato.pdf");

        ResponseEntity<String> link = getComToken("/api/v1/arquivos/" + rg + "/link?baixar=true", tokenPrincipal);
        assertThat(link.getBody()).contains("https://armazenamento.teste/", "validade=60", "baixar=rg.pdf", "expiraEm");
        assertThat(status(getComToken("/api/v1/arquivos/" + rg + "/link", tokenVendedorA))).isEqualTo(404);
        assertThat(status(getComToken("/api/v1/arquivos/" + rg + "/link", tokenDivide))).isEqualTo(404);

        // No fechamento, quem divide abre os documentos comuns.
        assertThat(status(getComToken("/api/v1/arquivos/" + mat + "/link", tokenDivide))).isEqualTo(200);

        // Na trilha, os corretores só abrem o contrato assinado por todos.
        cenario.emTrilha(n);
        assertThat(status(getComToken("/api/v1/arquivos/" + mat + "/link", tokenDivide))).isEqualTo(404);
        assertThat(status(getComToken("/api/v1/arquivos/" + rg + "/link", tokenPrincipal))).isEqualTo(404);
        assertThat(status(getComToken("/api/v1/arquivos/" + assinado + "/link", tokenDivide))).isEqualTo(200);
        assertThat(status(getComToken("/api/v1/arquivos/" + assinado + "/link", tokenPrincipal))).isEqualTo(200);
        assertThat(status(getComToken("/api/v1/arquivos/" + mat + "/link", tokenVendedorA))).isEqualTo(200);
    }

    // ---------------------------------------------------------------- apoio

    /**
     * Um negócio no fechamento, com uma tarefa da Trilha sempre pendente: assim
     * anexar o último documento não fecha o checklist (o que levaria o negócio
     * para a trilha, onde o corretor só abre o contrato assinado).
     */
    private Negocio negocio() {
        Proposta proposta = cenario.proposta(cenario.imovel(a1, ImovelStatus.em_negociacao), p);
        cenario.divideComissao(proposta, x);
        Negocio n = cenario.negocio(proposta);
        cenario.tarefa(n, "Entrega de chaves", 9, "Liberar chaves", trilha, confirmacao, false, pendente);
        return n;
    }

    private ResponseEntity<String> enviar(Negocio n, ChecklistItem t, String nome, String tipo, byte[] conteudo,
                                          String pessoa, String token) {
        var arquivo = new ByteArrayResource(conteudo) {
            @Override
            public String getFilename() {
                return nome;
            }
        };
        HttpHeaders cabecalho = new HttpHeaders();
        cabecalho.setContentType(MediaType.parseMediaType(tipo));
        var corpo = new LinkedMultiValueMap<String, Object>();
        corpo.add("arquivo", new HttpEntity<>(arquivo, cabecalho));
        if (pessoa != null) corpo.add("pessoa", pessoa);
        return api.post().uri("/api/v1/negocios/" + n.getId() + "/tarefas/" + t.getId() + "/arquivos")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(corpo)
                .retrieve().toEntity(String.class);
    }

    /** O objeto JSON do anexo com este nome, dentro do checklist devolvido. */
    private static String trecho(String checklist, String nome) {
        int fim = checklist.indexOf("\"nomeOriginal\":\"" + nome + "\"");
        int inicio = checklist.lastIndexOf('{', fim);
        return checklist.substring(inicio, checklist.indexOf('}', fim) + 1);
    }

    private static String idDoArquivo(String checklist, String nome) {
        return campo(trecho(checklist, nome), "id");
    }

    private static int status(ResponseEntity<String> r) {
        return r.getStatusCode().value();
    }
}
