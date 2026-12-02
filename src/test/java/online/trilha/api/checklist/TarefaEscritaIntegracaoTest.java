package online.trilha.api.checklist;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelRepository;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioRepository;
import online.trilha.api.negocio.NegocioStatus;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.proposta.Proposta;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import static online.trilha.api.checklist.ChecklistAtor.*;
import static online.trilha.api.checklist.ChecklistStatus.*;
import static online.trilha.api.checklist.ChecklistTipo.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * As escritas do checklist. Cada teste monta o próprio negócio da incorporadora A,
 * com corretor principal P e o Parceiro Trilha X dividindo a comissão.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TarefaEscritaIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;
    @Autowired
    private NegocioRepository negocios;
    @Autowired
    private ImovelRepository imoveis;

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
    void cadaUmMarcaSoAsTarefasDele() {
        Negocio n = negocio();
        ChecklistItem doCorretor = cenario.tarefa(n, "Comprador", 1, "Confirma comprador", parceiro, confirmacao, false, pendente);
        ChecklistItem doVendedor = cenario.tarefa(n, "Imovel", 1, "Confirma imovel", incorporadora, confirmacao, false, pendente);
        ChecklistItem daTrilha = cenario.tarefa(n, "Contrato", 2, "Confirma contrato", trilha, confirmacao, false, pendente);

        assertThat(status(concluir(n, doVendedor, tokenPrincipal))).isEqualTo(403);
        assertThat(status(concluir(n, doCorretor, tokenVendedorA))).isEqualTo(403);
        assertThat(status(concluir(n, daTrilha, tokenVendedorA))).isEqualTo(403);
        assertThat(status(concluir(n, doCorretor, tokenDivide))).isEqualTo(403);
        assertThat(status(concluir(n, doVendedor, tokenVendedorB))).isEqualTo(404);

        ResponseEntity<String> doP = concluir(n, doCorretor, tokenPrincipal);
        assertThat(status(doP)).isEqualTo(200);
        assertThat(status(concluir(n, doVendedor, tokenVendedorA))).isEqualTo(200);
        assertThat(status(concluir(n, daTrilha, tokenAdmin))).isEqualTo(200);
    }

    @Test
    void documentoPedeArquivoParaFecharEParaReabrirPrecisaTirarOArquivo() {
        Negocio n = negocio();
        ChecklistItem rg = cenario.tarefa(n, "Comprador", 1, "RG do comprador", parceiro, documento, false, pendente);
        cenario.tarefa(n, "Contrato", 2, "Contrato", trilha, confirmacao, false, pendente);

        assertThat(concluir(n, rg, tokenPrincipal).getBody()).contains("Anexe pelo menos um arquivo");

        cenario.arquivo(rg, "rg.pdf");
        assertThat(status(concluir(n, rg, tokenPrincipal))).isEqualTo(200);
        assertThat(acao(n, rg, "reabrir", tokenPrincipal).getBody()).contains("Para reabrir, remova os arquivos");
    }

    @Test
    void formularioPedeAFichaCerta() {
        Negocio n = negocio();
        ChecklistItem doComprador = cenario.tarefa(n, "Comprador", 1, "Ficha do comprador", parceiro, formulario, false, pendente);
        ChecklistItem doVendedor = cenario.tarefa(n, Fechamento.ETAPA_VENDEDOR, 1, "Dados do vendedor",
                incorporadora, formulario, false, pendente);
        cenario.tarefa(n, "Contrato", 2, "Contrato", trilha, confirmacao, false, pendente);

        assertThat(concluir(n, doComprador, tokenPrincipal).getBody()).contains("Preencha a ficha");
        assertThat(concluir(n, doVendedor, tokenVendedorA).getBody()).contains("Preencha os dados do vendedor");

        cenario.fichaComprador(n);
        cenario.fichaVendedor(n);
        assertThat(status(concluir(n, doComprador, tokenPrincipal))).isEqualTo(200);
        assertThat(status(concluir(n, doVendedor, tokenVendedorA))).isEqualTo(200);
    }

    @Test
    void soATrilhaDispensaESoOQueEstaPendente() {
        Negocio n = negocio();
        ChecklistItem vistoria = cenario.tarefa(n, "Imovel", 1, "Vistoria", incorporadora, confirmacao, false, pendente);
        ChecklistItem feita = cenario.tarefa(n, "Imovel", 1, "Habite-se", incorporadora, confirmacao, false, concluido);
        cenario.tarefa(n, "Contrato", 2, "Contrato", trilha, confirmacao, false, pendente);

        assertThat(status(dispensar(n, vistoria, "Casa sem condominio", tokenVendedorA))).isEqualTo(403);
        assertThat(dispensar(n, feita, "Nao precisa", tokenAdmin).getBody()).contains("pendente pode ser dispensada");
        assertThat(status(dispensar(n, vistoria, "  ", tokenAdmin))).isEqualTo(400);

        ResponseEntity<String> dispensada = dispensar(n, vistoria, "Casa sem condominio", tokenAdmin);
        assertThat(dispensada.getBody()).contains("\"status\":\"nao_se_aplica\"", "Casa sem condominio");
        assertThat(concluir(n, vistoria, tokenVendedorA).getBody()).contains("Desfa");

        // Desfazer limpa o motivo (o banco amarra motivo e dispensa).
        assertThat(acao(n, vistoria, "reabrir", tokenAdmin).getBody()).doesNotContain("Casa sem condominio");
    }

    @Test
    void oFimDoChecklistComecaATrilhaEReabrirVoltaAoFechamento() {
        Negocio n = negocio();
        cenario.tarefa(n, "Comprador", 1, "Feita", parceiro, confirmacao, false, concluido);
        cenario.tarefa(n, "Imovel", 1, "Dispensada", incorporadora, confirmacao, false, nao_se_aplica);
        ChecklistItem chaves = cenario.tarefa(n, "Entrega de chaves", 2, "Liberar chaves", trilha, confirmacao, false, pendente);

        assertThat(status(concluir(n, chaves, tokenAdmin))).isEqualTo(200);
        Negocio depois = negocios.findById(n.getId()).orElseThrow();
        assertThat(depois.getStatus()).isEqualTo(NegocioStatus.em_jornada);
        assertThat(depois.getJornadaInicio()).isNotNull();
        assertThat(statusDoImovel(n)).isEqualTo(ImovelStatus.em_trilha);

        assertThat(status(acao(n, chaves, "reabrir", tokenAdmin))).isEqualTo(200);
        assertThat(negocios.findById(n.getId()).orElseThrow().getStatus()).isEqualTo(NegocioStatus.em_fechamento);
        assertThat(statusDoImovel(n)).isEqualTo(ImovelStatus.em_negociacao);
    }

    @Test
    void creditoReprovadoNaoFechaNada() {
        Negocio n = negocio();
        ChecklistItem credito = cenario.tarefa(n, "Credito", 1, "Analise de credito", trilha, veredito, true, pendente);
        ChecklistItem simples = cenario.tarefa(n, "Contrato", 2, "Contrato", trilha, confirmacao, false, concluido);

        assertThat(status(concluir(n, credito, tokenAdmin))).isEqualTo(422);
        assertThat(veredito(n, simples, false).getBody()).contains("aprovado ou reprovado");

        assertThat(veredito(n, credito, false).getBody()).contains("\"status\":\"reprovado\"");
        assertThat(negocios.findById(n.getId()).orElseThrow().getStatus()).isEqualTo(NegocioStatus.em_fechamento);

        veredito(n, credito, true);
        assertThat(negocios.findById(n.getId()).orElseThrow().getStatus()).isEqualTo(NegocioStatus.em_jornada);
    }

    @Test
    void naTrilhaOCorretorSoLeENegocioCanceladoNaoMuda() {
        Negocio naTrilha = negocio();
        ChecklistItem doCorretor = cenario.tarefa(naTrilha, "Comprador", 1, "Confirma", parceiro, confirmacao, false, pendente);
        cenario.emTrilha(naTrilha);
        assertThat(status(concluir(naTrilha, doCorretor, tokenPrincipal))).isEqualTo(403);

        Negocio cancelado = negocio();
        ChecklistItem daTrilha = cenario.tarefa(cancelado, "Contrato", 1, "Contrato", trilha, confirmacao, false, pendente);
        cenario.cancelar(cancelado, "Desistiu");
        assertThat(concluir(cancelado, daTrilha, tokenAdmin).getBody()).contains("cancelado");
    }

    @Test
    void validadeEReferencia() {
        Negocio n = negocio();
        ChecklistItem apolice = cenario.tarefa(n, "Seguro", 1, "Apolice", trilha, confirmacao, false, concluido);
        cenario.tarefa(n, "Contrato", 2, "Contrato", trilha, confirmacao, false, pendente);
        String rota = rota(n, apolice);

        assertThat(putComToken(rota + "/validade", "{\"validoAte\": \"2027-01-31\"}", tokenAdmin).getBody())
                .contains("\"validoAte\":\"2027-01-31\"");
        assertThat(putComToken(rota + "/referencia", "{\"referencia\": \" APL-123 \"}", tokenAdmin).getBody())
                .contains("\"referenciaExterna\":\"APL-123\"");
        assertThat(putComToken(rota + "/validade", "{}", tokenAdmin).getStatusCode().value()).isEqualTo(400);
    }

    // ---------------------------------------------------------------- apoio

    private Negocio negocio() {
        Proposta proposta = cenario.proposta(cenario.imovel(a1, ImovelStatus.em_negociacao), p);
        cenario.divideComissao(proposta, x);
        return cenario.negocio(proposta);
    }

    private ImovelStatus statusDoImovel(Negocio n) {
        return imoveis.findById(n.getImovel().getId()).orElseThrow().getStatus();
    }

    private static String rota(Negocio n, ChecklistItem t) {
        return "/api/v1/negocios/" + n.getId() + "/tarefas/" + t.getId();
    }

    private ResponseEntity<String> acao(Negocio n, ChecklistItem t, String acao, String token) {
        return postComToken(rota(n, t) + "/" + acao, null, token);
    }

    private ResponseEntity<String> concluir(Negocio n, ChecklistItem t, String token) {
        return acao(n, t, "concluir", token);
    }

    private ResponseEntity<String> dispensar(Negocio n, ChecklistItem t, String motivo, String token) {
        return postComToken(rota(n, t) + "/dispensar", "{\"motivo\": \"" + motivo + "\"}", token);
    }

    private ResponseEntity<String> veredito(Negocio n, ChecklistItem t, boolean aprovado) {
        return postComToken(rota(n, t) + "/veredito", "{\"aprovado\": " + aprovado + "}", tokenAdmin);
    }

    private static int status(ResponseEntity<String> r) {
        return r.getStatusCode().value();
    }
}
