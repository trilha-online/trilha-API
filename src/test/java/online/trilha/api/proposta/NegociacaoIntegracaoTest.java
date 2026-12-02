package online.trilha.api.proposta;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.condicao.CalculadoraDeCondicao;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraTipo;
import online.trilha.api.parceiro.Parceiro;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A negociação aberta pela Trilha. Cenário: incorporadora A com a opção padrão
 * (20%, sem ato, 24 meses) e unidades de R$ 600 mil; corretor P vinculado à A,
 * Parceiro Trilha X, corretor Q da incorporadora B; um proprietário PF com um local.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class NegociacaoIntegracaoTest extends BaseIntegracaoTest {

    private static final String ROTA = "/api/v1/negociacoes";

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenP;
    private Parceiro p, x, q;
    private Empreendimento a1, localPf;

    @BeforeAll
    void montarCenario() {
        Conta contaP = cenario.conta(ContaTipo.parceiro);
        Incorporadora incA = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        Incorporadora incB = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        Incorporadora pf = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        pf.setTipo(IncorporadoraTipo.proprietario_pf);
        pf = cenario.salvar(pf);
        cenario.opcao(incA, 1);
        p = cenario.corretor(contaP, incA);
        x = cenario.corretor(cenario.conta(ContaTipo.parceiro), null);
        q = cenario.corretor(cenario.conta(ContaTipo.parceiro), incB);
        a1 = cenario.empreendimento(incA, true);
        localPf = cenario.empreendimento(pf, true);

        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
        tokenP = cenario.token(contaP);
    }

    @Test
    void comACondicaoDoCadastroONegocioJaNasceAberto() {
        Imovel unidade = cenario.imovel(a1, ImovelStatus.disponivel);
        ResponseEntity<String> resposta = abrir(corpo(a1, unidade, "\"ordem\": 1, \"parceiroId\": \"" + p.getId() + "\"", cpf()));

        assertThat(resposta.getStatusCode().value()).as(resposta.getBody()).isEqualTo(201);
        String negocio = negocio(resposta);
        assertThat(negocio).contains("\"corretorPrincipal\":{\"id\":\"" + p.getId() + "\"", "\"vendaDireta\":false");
        assertThat(proposta(resposta)).contains("\"status\":\"aceita\"", "\"origem\":\"trilha\"", "\"valorParcela\":6192.59");
    }

    @Test
    void vendaDiretaNaoTemCorretor() {
        ResponseEntity<String> resposta = abrir(corpo(a1, cenario.imovel(a1, ImovelStatus.disponivel), "\"ordem\": 1", cpf()));

        assertThat(resposta.getStatusCode().value()).as(resposta.getBody()).isEqualTo(201);
        assertThat(negocio(resposta)).contains("\"vendaDireta\":true").doesNotContain("corretorPrincipal");
    }

    @Test
    void condicaoEspecialRecalculaEDivideAComissao() {
        String especial = "\"especial\": {\"valorImovel\": 550000, \"percentualEntrada\": 25, \"percentualAto\": 5, "
                + "\"prazoMeses\": 30, \"percentualComissao\": 6, \"motivo\": \"Cliente a vista no ato\", \"corretores\": ["
                + "{\"parceiroId\": \"" + p.getId() + "\", \"pontos\": 3.6, \"principal\": true},"
                + "{\"parceiroId\": \"" + x.getId() + "\", \"pontos\": 2.4, \"principal\": false}]}";
        ResponseEntity<String> resposta = abrir(corpo(a1, cenario.imovel(a1, ImovelStatus.disponivel), especial, cpf()));
        assertThat(resposta.getStatusCode().value()).as(resposta.getBody()).isEqualTo(201);

        // Os números saem da mesma calculadora conferida com o painel.
        var esperado = CalculadoraDeCondicao.calcular(new BigDecimal("550000"), 30, new BigDecimal("25"),
                new BigDecimal("5"), new BigDecimal("6")).orElseThrow();
        assertThat(proposta(resposta)).contains("\"condicaoEspecial\":true",
                "\"valorParcela\":" + esperado.parcela().toPlainString());
        String negocio = negocio(resposta);
        assertThat(negocio).contains("Cliente a vista no ato", p.getId().toString(), x.getId().toString(),
                "\"principal\":true", "\"principal\":false");
    }

    @Test
    void imovelDoProprietarioPfSaiPorCondicaoEspecial() {
        Imovel unidade = cenario.imovel(localPf, ImovelStatus.disponivel);
        String especial = "\"especial\": {\"valorImovel\": 420000, \"percentualEntrada\": 20, \"percentualAto\": 0, "
                + "\"prazoMeses\": 24, \"percentualComissao\": 6}";

        assertThat(abrir(corpo(localPf, unidade, "\"ordem\": 1", cpf())).getStatusCode().value()).isEqualTo(422);
        assertThat(abrir(corpo(localPf, unidade, especial, cpf())).getStatusCode().value()).isEqualTo(201);
    }

    @Test
    void travasDaCondicaoEspecial() {
        String naoCabe = "\"especial\": {\"valorImovel\": 600000, \"percentualEntrada\": 5, \"percentualAto\": 0, "
                + "\"prazoMeses\": 24, \"percentualComissao\": 8}";
        assertThat(abrir(corpo(a1, cenario.imovel(a1, ImovelStatus.disponivel), naoCabe, cpf())).getBody())
                .contains("maior que o que se paga parcelado");

        String doisPrincipais = "\"especial\": {\"valorImovel\": 600000, \"percentualEntrada\": 20, \"percentualAto\": 0, "
                + "\"prazoMeses\": 24, \"percentualComissao\": 6, \"corretores\": ["
                + "{\"parceiroId\": \"" + p.getId() + "\", \"pontos\": 3, \"principal\": true},"
                + "{\"parceiroId\": \"" + x.getId() + "\", \"pontos\": 3, \"principal\": true}]}";
        assertThat(abrir(corpo(a1, cenario.imovel(a1, ImovelStatus.disponivel), doisPrincipais, cpf())).getBody())
                .contains("Marque um corretor como principal");

        String passaDaComissao = doisPrincipais.replace("\"pontos\": 3, \"principal\": true},", "\"pontos\": 5, \"principal\": true},")
                .replace("\"pontos\": 3, \"principal\": true}]", "\"pontos\": 3, \"principal\": false}]");
        assertThat(abrir(corpo(a1, cenario.imovel(a1, ImovelStatus.disponivel), passaDaComissao, cpf())).getBody())
                .contains("passa da comiss");
    }

    @Test
    void corretorDeOutraIncorporadoraNaoEntraENadaFicaGravado() {
        Imovel unidade = cenario.imovel(a1, ImovelStatus.disponivel);
        ResponseEntity<String> resposta = abrir(corpo(a1, unidade, "\"ordem\": 1, \"parceiroId\": \"" + q.getId() + "\"", cpf()));

        assertThat(resposta.getStatusCode().value()).isEqualTo(422);
        // A unidade continua à venda: a recusa veio antes de gravar qualquer coisa.
        assertThat(abrir(corpo(a1, unidade, "\"ordem\": 1", cpf())).getStatusCode().value()).isEqualTo(201);
    }

    @Test
    void naoPassaPelaTravaDeCpfEAtualizaOComprador() {
        Proposta aberta = cenario.proposta(cenario.imovel(a1, ImovelStatus.disponivel), p);
        // O CPF do cenário não é um CPF válido: só para este teste, troca por um válido no próprio cadastro.
        String valido = cpf();
        cenario.trocarCpf(aberta.getComprador(), valido);

        String corpo = corpo(a1, cenario.imovel(a1, ImovelStatus.disponivel), "\"ordem\": 1", valido)
                .replace("comprador@trilha.test", "novo-email@trilha.test");
        ResponseEntity<String> resposta = abrir(corpo);

        assertThat(resposta.getStatusCode().value()).as(resposta.getBody()).isEqualTo(201);
        assertThat(negocio(resposta)).contains("novo-email@trilha.test");
    }

    @Test
    void soATrilhaNegociaEOSistemaAntigoFicaMarcado() {
        String json = corpo(a1, cenario.imovel(a1, ImovelStatus.disponivel), "\"ordem\": 1", cpf());

        assertThat(postComToken(ROTA, json, tokenP).getStatusCode().value()).isEqualTo(403);

        ResponseEntity<String> antigo = abrir(json.replace("\"ordem\": 1", "\"ordem\": 1, \"doSistemaAntigo\": true"));
        assertThat(negocio(antigo)).contains("\"doSistemaAntigo\":true");
    }

    // ---------------------------------------------------------------- apoio

    private ResponseEntity<String> abrir(String json) {
        return postComToken(ROTA, json, tokenAdmin);
    }

    private String negocio(ResponseEntity<String> aberta) {
        return getComToken("/api/v1/negocios/" + campo(aberta.getBody(), "negocioId"), tokenAdmin).getBody();
    }

    private String proposta(ResponseEntity<String> aberta) {
        return getComToken("/api/v1/propostas/" + campo(aberta.getBody(), "propostaId"), tokenAdmin).getBody();
    }

    private static String corpo(Empreendimento e, Imovel unidade, String condicao, String cpf) {
        return "{\"empreendimentoId\": \"" + e.getId() + "\", \"imovelId\": \"" + unidade.getId() + "\", "
                + condicao + ", "
                + "\"comprador\": {\"nome\": \"Comprador Teste\", \"cpf\": \"" + cpf + "\", "
                + "\"email\": \"comprador@trilha.test\", \"telefone\": \"53999990000\"}}";
    }

    /** Um CPF válido e novo a cada chamada. */
    static String cpf() {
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
