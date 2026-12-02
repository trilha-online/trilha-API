package online.trilha.api.proposta;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.parceiro.ParceiroOrigem;
import online.trilha.api.parceiro.ParceiroRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Envio de proposta pelo simulador. Cenário: incorporadora A com a opção padrão
 * (20% de entrada, sem ato, 24 meses) e o empreendimento A1 com unidades de
 * R$ 600 mil; corretor P vinculado à A e Parceiro Trilha X, os dois com login;
 * corretor Q vinculado à incorporadora B, com login; admin.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EnvioPropostaIntegracaoTest extends BaseIntegracaoTest {

    private static final String ROTA = "/api/v1/simulador/propostas";

    @Autowired
    private CenarioDeAcesso cenario;

    @Autowired
    private ParceiroRepository parceiros;

    private String tokenAdmin, tokenP, tokenX, tokenQ;
    private Parceiro p;
    private Empreendimento a1;
    private Imovel emNegociacao;

    @BeforeAll
    void montarCenario() {
        Conta contaP = cenario.conta(ContaTipo.parceiro);
        Conta contaX = cenario.conta(ContaTipo.parceiro);
        Conta contaQ = cenario.conta(ContaTipo.parceiro);
        Incorporadora incA = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        Incorporadora incB = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        cenario.opcao(incA, 1);
        p = cenario.corretor(contaP, incA);
        cenario.corretor(contaX, null);
        cenario.corretor(contaQ, incB);
        a1 = cenario.empreendimento(incA, true);
        emNegociacao = cenario.imovel(a1, ImovelStatus.em_negociacao);

        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
        tokenP = cenario.token(contaP);
        tokenX = cenario.token(contaX);
        tokenQ = cenario.token(contaQ);
    }

    @Test
    void corretorLogadoEnviaEOsNumerosVemCongelados() {
        Imovel unidade = cenario.imovel(a1, ImovelStatus.disponivel);
        ResponseEntity<String> resposta = enviar(tokenP, corpo(unidade, 1, cpf(), null, null));

        assertThat(resposta.getStatusCode().value()).isEqualTo(201);
        assertThat(campo(resposta.getBody(), "codigo")).startsWith("PRP-");

        String proposta = getComToken("/api/v1/propostas/" + campo(resposta.getBody(), "propostaId"), tokenP).getBody();
        assertThat(proposta).contains("\"status\":\"enviada\"", "\"origem\":\"simulador\"",
                "\"valorParcela\":6192.59", "\"corretorPrincipalId\":\"" + p.getId() + "\"");
        assertThat(getComToken("/api/v1/avisos", tokenAdmin).getBody()).contains("Nova proposta " + campo(resposta.getBody(), "codigo"));
    }

    @Test
    void corretorSemLoginNovoNasceCadastradoComConviteEDepoisEhReaproveitado() {
        String email = "novo-" + UUID.randomUUID().toString().substring(0, 8) + "@trilha.test";
        String corretor = corretor(email);

        ResponseEntity<String> primeira = enviar(null, corpo(cenario.imovel(a1, ImovelStatus.disponivel), 1, cpf(), corretor, "incorporadora"));
        assertThat(primeira.getStatusCode().value()).isEqualTo(201);
        assertThat(primeira.getBody()).contains("\"corretorNovo\":true");

        Parceiro criado = parceiros.porEmailOuDocumento(email, null).getFirst();
        assertThat(criado.getOrigem()).isEqualTo(ParceiroOrigem.proposta);
        assertThat(criado.getConta()).isNull();
        assertThat(criado.getConviteToken()).hasSize(48);

        ResponseEntity<String> segunda = enviar(null, corpo(cenario.imovel(a1, ImovelStatus.disponivel), 1, cpf(), corretor, "incorporadora"));
        assertThat(segunda.getBody()).contains("\"corretorNovo\":false");
        assertThat(parceiros.porEmailOuDocumento(email, null)).hasSize(1);
    }

    @Test
    void quemJaTemLoginPrecisaEntrarAntes() {
        ResponseEntity<String> resposta = enviar(null,
                corpo(cenario.imovel(a1, ImovelStatus.disponivel), 1, cpf(), corretor(p.getEmail()), "incorporadora"));

        assertThat(resposta.getStatusCode().value()).isEqualTo(422);
        assertThat(resposta.getBody()).contains("Entre na sua conta");
    }

    @Test
    void umaPropostaAbertaPorCpf() {
        String cpf = cpf();
        assertThat(enviar(tokenP, corpo(cenario.imovel(a1, ImovelStatus.disponivel), 1, cpf, null, null))
                .getStatusCode().value()).isEqualTo(201);

        ResponseEntity<String> outra = enviar(tokenX, corpo(cenario.imovel(a1, ImovelStatus.disponivel), 1, cpf, null, null));
        assertThat(outra.getStatusCode().value()).isEqualTo(422);
        assertThat(outra.getBody()).contains("proposta em an");
    }

    @Test
    void corretorDeOutraIncorporadoraNaoVendeEsteEstoque() {
        ResponseEntity<String> resposta = enviar(tokenQ, corpo(cenario.imovel(a1, ImovelStatus.disponivel), 1, cpf(), null, null));

        assertThat(resposta.getStatusCode().value()).isEqualTo(422);
        assertThat(resposta.getBody()).contains("outra incorporadora");
    }

    @Test
    void unidadeQueSaiuOuCondicaoQueNaoValeDao422() {
        assertThat(enviar(tokenP, corpo(emNegociacao, 1, cpf(), null, null)).getBody()).contains("mais dispon");
        assertThat(enviar(tokenP, corpo(cenario.imovel(a1, ImovelStatus.disponivel), 9, cpf(), null, null)).getBody())
                .contains("vale mais");
    }

    @Test
    void soCorretorEnviaPeloSimulador() {
        assertThat(enviar(tokenAdmin, corpo(cenario.imovel(a1, ImovelStatus.disponivel), 1, cpf(), null, null))
                .getStatusCode().value()).isEqualTo(403);
    }

    @Test
    void dadosInvalidosDao400ESemVinculoDa422() {
        ResponseEntity<String> cpfRuim = enviar(tokenP, corpo(cenario.imovel(a1, ImovelStatus.disponivel), 1, "111.111.111-11", null, null));
        assertThat(cpfRuim.getStatusCode().value()).isEqualTo(400);
        assertThat(cpfRuim.getBody()).contains("comprador.cpf");

        String email = "sem-vinculo-" + UUID.randomUUID().toString().substring(0, 8) + "@trilha.test";
        assertThat(enviar(null, corpo(cenario.imovel(a1, ImovelStatus.disponivel), 1, cpf(), corretor(email), null))
                .getStatusCode().value()).isEqualTo(422);
    }

    // ---------------------------------------------------------------- apoio

    private ResponseEntity<String> enviar(String token, String json) {
        var requisicao = api.post().uri(ROTA).contentType(MediaType.APPLICATION_JSON);
        if (token != null) requisicao = requisicao.header("Authorization", "Bearer " + token);
        return requisicao.body(json).retrieve().toEntity(String.class);
    }

    private String corpo(Imovel unidade, int ordem, String cpf, String corretor, String vinculo) {
        return "{\"empreendimentoId\": \"" + a1.getId() + "\", \"imovelId\": \"" + unidade.getId() + "\", "
                + "\"ordem\": " + ordem + ", "
                + "\"comprador\": {\"nome\": \"Comprador Teste\", \"cpf\": \"" + cpf + "\", "
                + "\"email\": \"comprador@trilha.test\", \"telefone\": \"(53) 99999-0000\"}"
                + (corretor == null ? "" : ", \"corretor\": " + corretor)
                + (vinculo == null ? "" : ", \"vinculo\": \"" + vinculo + "\"")
                + "}";
    }

    private static String corretor(String email) {
        return "{\"nome\": \"Corretor Novo\", \"email\": \"" + email + "\", \"telefone\": \"53988887777\"}";
    }

    /** Um CPF válido e novo a cada chamada. */
    private static String cpf() {
        int[] d = new int[11];
        do {
            for (int i = 0; i < 9; i++) d[i] = ThreadLocalRandom.current().nextInt(10);
        } while (d[0] == d[1] && d[1] == d[2]);
        d[9] = dv(d, 9);
        d[10] = dv(d, 10);
        StringBuilder s = new StringBuilder();
        for (int x : d) s.append(x);
        return s.toString();
    }

    private static int dv(int[] d, int quantos) {
        int soma = 0;
        for (int i = 0; i < quantos; i++) soma += d[i] * (quantos + 1 - i);
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }
}
