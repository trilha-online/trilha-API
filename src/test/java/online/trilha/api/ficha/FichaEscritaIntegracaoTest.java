package online.trilha.api.ficha;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.checklist.ChecklistItem;
import online.trilha.api.checklist.ChecklistItemRepository;
import online.trilha.api.checklist.ChecklistStatus;
import online.trilha.api.checklist.Fechamento;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraRepository;
import online.trilha.api.incorporadora.IncorporadoraTipo;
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

import java.util.concurrent.ThreadLocalRandom;

import static online.trilha.api.checklist.ChecklistAtor.*;
import static online.trilha.api.checklist.ChecklistStatus.*;
import static online.trilha.api.checklist.ChecklistTipo.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Salvar as fichas. Incorporadora A (com corretor principal P e o Parceiro Trilha X
 * dividindo a comissão) e um proprietário PF com um local, vendido pelo corretor P.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FichaEscritaIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;
    @Autowired
    private ChecklistItemRepository tarefas;
    @Autowired
    private NegocioRepository negocios;
    @Autowired
    private IncorporadoraRepository incorporadoras;

    private String tokenAdmin, tokenVendedorA, tokenVendedorB, tokenPf, tokenPrincipal, tokenDivide;
    private Parceiro p, x;
    private Empreendimento a1, localPf;
    private Incorporadora pf;

    @BeforeAll
    void montarCenario() {
        Conta vendedorA = cenario.conta(ContaTipo.incorporadora);
        Conta vendedorB = cenario.conta(ContaTipo.incorporadora);
        Conta contaPf = cenario.conta(ContaTipo.incorporadora);
        Conta contaP = cenario.conta(ContaTipo.parceiro);
        Conta contaX = cenario.conta(ContaTipo.parceiro);
        Incorporadora incA = cenario.incorporadora(vendedorA);
        cenario.incorporadora(vendedorB);
        pf = cenario.incorporadora(contaPf);
        pf.setTipo(IncorporadoraTipo.proprietario_pf);
        pf = cenario.salvar(pf);
        p = cenario.corretor(contaP, null);
        x = cenario.corretor(contaX, null);
        a1 = cenario.empreendimento(incA, true);
        localPf = cenario.empreendimento(pf, true);

        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
        tokenVendedorA = cenario.token(vendedorA);
        tokenVendedorB = cenario.token(vendedorB);
        tokenPf = cenario.token(contaPf);
        tokenPrincipal = cenario.token(contaP);
        tokenDivide = cenario.token(contaX);
    }

    @Test
    void oCorretorPreencheEAFichaConcluiATarefaDele() {
        Negocio n = negocio(a1);
        ChecklistItem ficha = cenario.tarefa(n, "Comprador", 1, "Ficha do comprador", parceiro, formulario, false, pendente);
        ChecklistItem doVendedor = cenario.tarefa(n, Fechamento.ETAPA_VENDEDOR, 1, "Dados do vendedor",
                incorporadora, formulario, false, pendente);

        ResponseEntity<String> salva = putComToken(rotaComprador(n), solteiro("+55 (53) 99999-0000"), tokenPrincipal);

        assertThat(salva.getStatusCode().value()).as(salva.getBody()).isEqualTo(200);
        assertThat(salva.getBody()).contains("\"nome\":\"Joana Compradora\"", "\"telefone\":\"53999990000\"",
                "\"email\":\"joana@trilha.test\"");
        assertThat(status(ficha)).isEqualTo(concluido);
        assertThat(status(doVendedor)).isEqualTo(pendente);
    }

    @Test
    void casadoPedeConjugeERegimeECorrigirParaSolteiroApagaOConjuge() {
        Negocio n = negocio(a1);
        cenario.tarefa(n, "Contrato", 2, "Contrato", trilha, confirmacao, false, pendente);

        String casadoSemConjuge = solteiro("53999990000").replace("\"solteiro\"", "\"casado\"");
        ResponseEntity<String> recusada = putComToken(rotaComprador(n), casadoSemConjuge, tokenAdmin);
        assertThat(recusada.getStatusCode().value()).isEqualTo(400);
        assertThat(recusada.getBody()).contains("regimeEscolhido", "conjugePreenchido");

        ResponseEntity<String> casado = putComToken(rotaComprador(n), casado(), tokenAdmin);
        assertThat(casado.getStatusCode().value()).as(casado.getBody()).isEqualTo(200);
        assertThat(casado.getBody()).contains("\"regimeBens\":\"comunhao_parcial\"", "Carlos Conjuge");

        ResponseEntity<String> solteiro = putComToken(rotaComprador(n), solteiro("53999990000"), tokenAdmin);
        assertThat(solteiro.getBody()).doesNotContain("Carlos Conjuge", "regimeBens");
    }

    @Test
    void soATrilhaEOPrincipalNoFechamentoEditamAFichaDoComprador() {
        Negocio n = negocio(a1);
        cenario.tarefa(n, "Contrato", 2, "Contrato", trilha, confirmacao, false, pendente);
        String json = solteiro("53999990000");

        assertThat(putComToken(rotaComprador(n), json, tokenVendedorA).getStatusCode().value()).isEqualTo(403);
        assertThat(putComToken(rotaComprador(n), json, tokenDivide).getStatusCode().value()).isEqualTo(403);
        assertThat(putComToken(rotaComprador(n), json, tokenVendedorB).getStatusCode().value()).isEqualTo(404);

        Negocio naTrilha = cenario.emTrilha(negocio(a1));
        assertThat(putComToken(rotaComprador(naTrilha), json, tokenPrincipal).getStatusCode().value()).isEqualTo(403);
        assertThat(putComToken(rotaComprador(naTrilha), json, tokenAdmin).getStatusCode().value()).isEqualTo(200);

        Negocio cancelado = cenario.cancelar(negocio(a1), "Desistiu");
        assertThat(putComToken(rotaComprador(cancelado), json, tokenAdmin).getBody()).contains("cancelado");
    }

    @Test
    void aUltimaFichaFechaOChecklist() {
        Negocio n = negocio(a1);
        cenario.tarefa(n, "Imovel", 1, "Feita", incorporadora, confirmacao, false, concluido);
        cenario.tarefa(n, "Comprador", 1, "Ficha do comprador", parceiro, formulario, false, pendente);

        putComToken(rotaComprador(n), solteiro("53999990000"), tokenPrincipal);

        assertThat(negocios.findById(n.getId()).orElseThrow().getStatus()).isEqualTo(NegocioStatus.em_jornada);
    }

    @Test
    void oProprietarioPreencheOsDadosDeleQueVoltamParaOCadastro() {
        Negocio n = negocio(localPf);
        ChecklistItem dados = cenario.tarefa(n, Fechamento.ETAPA_VENDEDOR, 1, "Dados do vendedor",
                incorporadora, formulario, false, pendente);
        cenario.tarefa(n, "Contrato", 2, "Contrato", trilha, confirmacao, false, pendente);
        String cpf = cpf();
        String json = "{\"vendedor\": {\"nome\": \"Pedro Proprietario\", \"email\": \"Pedro@Trilha.test\", "
                + "\"telefone\": \"53988887777\", \"cpf\": \"" + cpf + "\", \"rg\": \"  \", \"estadoCivil\": \"divorciado\"}, "
                + "\"banco\": {\"banco\": \"Inter\", \"agencia\": \"0001\", \"contaNumero\": \"12345-6\", \"chavePix\": \"pedro@pix.test\"}}";

        assertThat(putComToken(rotaVendedor(n), json, tokenPrincipal).getStatusCode().value()).isEqualTo(403);

        ResponseEntity<String> salva = putComToken(rotaVendedor(n), json, tokenPf);
        assertThat(salva.getStatusCode().value()).as(salva.getBody()).isEqualTo(200);
        assertThat(salva.getBody()).contains("\"email\":\"pedro@trilha.test\"", "\"chavePix\":\"pedro@pix.test\"")
                .doesNotContain("\"rg\"");
        assertThat(status(dados)).isEqualTo(concluido);

        Incorporadora cadastro = incorporadoras.findById(pf.getId()).orElseThrow();
        assertThat(cadastro.getRespCpf()).isEqualTo(cpf);
        assertThat(cadastro.getChavePix()).isEqualTo("pedro@pix.test");
        assertThat(cadastro.getNome()).isEqualTo("Pedro Proprietario");
    }

    @Test
    void vendedorCasadoPedeOsQuatroDadosDoConjuge() {
        Negocio n = negocio(localPf);
        cenario.tarefa(n, "Contrato", 2, "Contrato", trilha, confirmacao, false, pendente);
        String base = "{\"vendedor\": {\"nome\": \"Pedro Proprietario\", \"email\": \"pedro@trilha.test\", "
                + "\"telefone\": \"53988887777\", \"cpf\": \"" + cpf() + "\", \"estadoCivil\": \"casado\"}";

        assertThat(putComToken(rotaVendedor(n), base + "}", tokenAdmin).getBody()).contains("conjugePreenchido");
        assertThat(putComToken(rotaVendedor(n), base + ", \"conjuge\": {\"nome\": \"Ana\"}}", tokenAdmin).getBody())
                .contains("conjuge.email", "conjuge.cpf");

        String completo = base + ", \"conjuge\": {\"nome\": \"Ana Conjuge\", \"email\": \"ana@trilha.test\", "
                + "\"telefone\": \"53977776666\", \"cpf\": \"" + cpf() + "\"}}";
        ResponseEntity<String> salva = putComToken(rotaVendedor(n), completo, tokenAdmin);
        assertThat(salva.getStatusCode().value()).as(salva.getBody()).isEqualTo(200);
        assertThat(salva.getBody()).contains("Ana Conjuge");
    }

    // ---------------------------------------------------------------- apoio

    private Negocio negocio(Empreendimento e) {
        Proposta proposta = cenario.proposta(cenario.imovel(e, ImovelStatus.em_negociacao), p);
        cenario.divideComissao(proposta, x);
        return cenario.negocio(proposta);
    }

    private ChecklistStatus status(ChecklistItem t) {
        return tarefas.findById(t.getId()).orElseThrow().getStatus();
    }

    private static String rotaComprador(Negocio n) {
        return "/api/v1/negocios/" + n.getId() + "/ficha-comprador";
    }

    private static String rotaVendedor(Negocio n) {
        return "/api/v1/negocios/" + n.getId() + "/ficha-vendedor";
    }

    private static String pessoa(String nome, String email, String telefone) {
        return "\"nome\": \"" + nome + "\", \"email\": \"" + email + "\", \"telefone\": \"" + telefone + "\", "
                + "\"cpf\": \"" + cpf() + "\", \"rg\": \"1234567\", \"rgEmissor\": \"SSP/RS\", "
                + "\"endereco\": \"Rua A, 10, Pelotas\", \"profissao\": \"Professora\"";
    }

    private static String solteiro(String telefone) {
        return "{\"comprador\": {" + pessoa("Joana Compradora", "Joana@Trilha.test", telefone)
                + ", \"estadoCivil\": \"solteiro\"}}";
    }

    private static String casado() {
        return "{\"comprador\": {" + pessoa("Joana Compradora", "joana@trilha.test", "53999990000")
                + ", \"estadoCivil\": \"casado\", \"regimeBens\": \"comunhao_parcial\"}, "
                + "\"conjuge\": {" + pessoa("Carlos Conjuge", "carlos@trilha.test", "53988880000") + "}}";
    }

    /** Um CPF válido e novo a cada chamada. */
    private static String cpf() {
        int[] d = new int[11];
        do {
            for (int i = 0; i < 9; i++) d[i] = ThreadLocalRandom.current().nextInt(10);
        } while (d[0] == d[1] && d[1] == d[2]);
        for (int k = 9; k <= 10; k++) {
            int soma = 0;
            for (int i = 0; i < k; i++) soma += d[i] * (k + 1 - i);
            int resto = (soma * 10) % 11;
            d[k] = resto == 10 ? 0 : resto;
        }
        StringBuilder s = new StringBuilder();
        for (int v : d) s.append(v);
        return s.toString();
    }
}
