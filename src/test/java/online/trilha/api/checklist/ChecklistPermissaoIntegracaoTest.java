package online.trilha.api.checklist;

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

import static online.trilha.api.checklist.ChecklistAtor.*;
import static online.trilha.api.checklist.ChecklistStatus.*;
import static online.trilha.api.checklist.ChecklistTipo.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * O checklist de um negócio da incorporadora A, com corretor principal P e o
 * Parceiro Trilha X dividindo a comissão. As tarefas, com um anexo em cada
 * uma das quatro primeiras:
 *
 *   nível 1  Documentos do comprador (corretor) .......... concluída · rg-comprador.pdf
 *   nível 1  Documentos do imovel (incorporadora) ........ concluída · matricula.pdf
 *   nível 1  Analise de credito (Trilha, interna) ......... concluída · credito.pdf
 *   nível 1  Documentação do vendedor (incorporadora) .... concluída · rg-vendedor.pdf
 *   nível 2  Contrato (Trilha) ............................ pendente
 *   nível 2  Vistoria (incorporadora) ..................... dispensada
 *   nível 3  Assinatura (corretor) ........................ pendente
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ChecklistPermissaoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA, tokenVendedorB, tokenPrincipal, tokenDivide;
    private Negocio negocio;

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

        Proposta proposta = cenario.proposta(cenario.imovel(a1, ImovelStatus.em_negociacao), p);
        cenario.divideComissao(proposta, x);
        negocio = cenario.negocio(proposta);

        cenario.arquivo(cenario.tarefa(negocio, "Documentos do comprador", 1, "RG do comprador",
                parceiro, documento, false, concluido), "rg-comprador.pdf");
        cenario.arquivo(cenario.tarefa(negocio, "Documentos do imovel", 1, "Matricula",
                incorporadora, documento, false, concluido), "matricula.pdf");
        cenario.arquivo(cenario.tarefa(negocio, "Analise de credito", 1, "Analise de credito",
                trilha, veredito, true, concluido), "credito.pdf");
        cenario.arquivo(cenario.tarefa(negocio, Fechamento.ETAPA_VENDEDOR, 1, "RG do vendedor",
                incorporadora, documento, false, concluido), "rg-vendedor.pdf");
        cenario.tarefa(negocio, "Contrato", 2, "Minuta do contrato", trilha, documento, false, pendente);
        cenario.tarefa(negocio, "Vistoria", 2, "Vistoria do imovel", incorporadora, confirmacao, false, nao_se_aplica);
        cenario.tarefa(negocio, "Assinatura", 3, "Assinatura do comprador", parceiro, confirmacao, false, pendente);

        tokenAdmin = cenario.token(admin);
        tokenVendedorA = cenario.token(vendedorA);
        tokenVendedorB = cenario.token(vendedorB);
        tokenPrincipal = cenario.token(contaP);
        tokenDivide = cenario.token(contaX);
    }

    @Test
    void oAndamentoMostraDeQuemEABolaEOQueEstaLiberado() {
        String checklist = checklist(tokenAdmin);

        // 4 feitas de 6 que contam (a dispensada sai da conta) = 67%.
        assertThat(checklist).contains("\"progresso\":67", "\"nivelAberto\":2", "\"esperando\":[\"trilha\"]");
        assertThat(checklist).contains("\"nome\":\"Contrato\",\"nivel\":2,\"situacao\":\"liberada\"");
        assertThat(checklist).contains("\"nome\":\"Vistoria\",\"nivel\":2,\"situacao\":\"concluida\"");
        assertThat(checklist).contains("\"nome\":\"Assinatura\",\"nivel\":3,\"situacao\":\"bloqueada\"");
    }

    @Test
    void adminAbreTodosOsAnexos() {
        assertThat(checklist(tokenAdmin))
                .contains("rg-comprador.pdf", "matricula.pdf", "credito.pdf", "rg-vendedor.pdf");
    }

    @Test
    void vendedorAbreOsDeleENaoOsDoCompradorNemOsInternos() {
        String checklist = checklist(tokenVendedorA);

        assertThat(checklist).contains("matricula.pdf", "rg-vendedor.pdf");
        assertThat(checklist).doesNotContain("rg-comprador.pdf", "credito.pdf");
    }

    @Test
    void principalAbreOsDoCompradorENaoOsDoVendedorNemOsInternos() {
        String checklist = checklist(tokenPrincipal);

        assertThat(checklist).contains("rg-comprador.pdf", "matricula.pdf");
        assertThat(checklist).doesNotContain("credito.pdf", "rg-vendedor.pdf");
    }

    @Test
    void quemDivideVeTodasAsTarefasMasSoAbreOsAnexosComuns() {
        String checklist = checklist(tokenDivide);

        // Vê o processo inteiro, inclusive as tarefas que não são dele...
        assertThat(checklist).contains("RG do comprador", "Analise de credito", "Assinatura do comprador");
        // ...mas só abre o que é de todos.
        assertThat(checklist).contains("matricula.pdf");
        assertThat(checklist).doesNotContain("rg-comprador.pdf", "credito.pdf", "rg-vendedor.pdf");
    }

    @Test
    void checklistDeNegocioDeOutroDa404() {
        ResponseEntity<String> resposta =
                getComToken("/api/v1/negocios/" + negocio.getId() + "/checklist", tokenVendedorB);

        assertThat(resposta.getStatusCode().value()).isEqualTo(404);
    }

    private String checklist(String token) {
        ResponseEntity<String> resposta = getComToken("/api/v1/negocios/" + negocio.getId() + "/checklist", token);
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }
}
