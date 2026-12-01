package online.trilha.api.imovel;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraTipo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Cadastro de unidades e a regra do status (o fluxo manda; o admin é livre).
 * Cenário: incorporadora A (vendedor A, corretor P vinculado, empreendimento A1),
 * vendedor B de outra incorporadora, proprietário PF com um local, admin.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ImovelEscritaIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA, tokenVendedorB, tokenP, tokenProprietario;
    private Empreendimento a1, localPf;

    @BeforeAll
    void montarCenario() {
        Conta admin = cenario.conta(ContaTipo.trilha_admin);
        Conta vendedorA = cenario.conta(ContaTipo.incorporadora);
        Conta vendedorB = cenario.conta(ContaTipo.incorporadora);
        Conta contaP = cenario.conta(ContaTipo.parceiro);
        Conta proprietario = cenario.conta(ContaTipo.incorporadora);

        Incorporadora incA = cenario.incorporadora(vendedorA);
        cenario.incorporadora(vendedorB);
        cenario.corretor(contaP, incA);
        Incorporadora pf = cenario.incorporadora(proprietario);
        pf.setTipo(IncorporadoraTipo.proprietario_pf);
        pf = cenario.salvar(pf);

        a1 = cenario.empreendimento(incA, true);
        localPf = cenario.empreendimento(pf, true);

        tokenAdmin = cenario.token(admin);
        tokenVendedorA = cenario.token(vendedorA);
        tokenVendedorB = cenario.token(vendedorB);
        tokenP = cenario.token(contaP);
        tokenProprietario = cenario.token(proprietario);
    }

    @Test
    void vendedorCriaAUnidadeEOValorReajustadoVemDoBanco() {
        ResponseEntity<String> resposta = postComToken(imoveis(a1),
                "{\"identificacao\": \"Apto 101\", \"valor\": 600000, \"numQuartos\": 2, \"sacada\": true}",
                tokenVendedorA);

        assertThat(resposta.getStatusCode().value()).isEqualTo(201);
        assertThat(resposta.getBody()).contains("\"status\":\"disponivel\"", "\"valorReajustado\":663493.17",
                "\"sacada\":true");
    }

    @Test
    void proprietarioPfCriaAsUnidadesDoProprioLocal() {
        ResponseEntity<String> resposta = postComToken(imoveis(localPf),
                "{\"identificacao\": \"Apto 502\", \"valor\": 420000}", tokenProprietario);

        assertThat(resposta.getStatusCode().value()).isEqualTo(201);
    }

    @Test
    void identificacaoRepetidaNoMesmoEmpreendimentoDa422() {
        assertThat(postComToken(imoveis(a1), "{\"identificacao\": \"Casa 7\"}", tokenVendedorA)
                .getStatusCode().value()).isEqualTo(201);

        ResponseEntity<String> repetida = postComToken(imoveis(a1), "{\"identificacao\": \"casa 7\"}", tokenVendedorA);
        assertThat(repetida.getStatusCode().value()).isEqualTo(422);
        assertThat(repetida.getBody()).contains("casa 7");
    }

    @Test
    void vendedorNaoColocaStatusDoFluxo() {
        assertThat(postComToken(imoveis(a1), "{\"identificacao\": \"Apto 201\", \"status\": \"em_negociacao\"}",
                tokenVendedorA).getStatusCode().value()).isEqualTo(422);

        Imovel disponivel = cenario.imovel(a1, ImovelStatus.disponivel);
        String json = "{\"identificacao\": \"" + disponivel.getIdentificacao() + "\", \"status\": \"em_trilha\"}";
        assertThat(putComToken(imovel(a1, disponivel), json, tokenVendedorA).getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void unidadeComNegocioNaoMudaDeStatusPeloVendedorMasOsOutrosDadosSim() {
        Imovel emNegociacao = cenario.imovel(a1, ImovelStatus.em_negociacao);
        String ident = emNegociacao.getIdentificacao();

        String voltarDisponivel = "{\"identificacao\": \"" + ident + "\", \"status\": \"disponivel\"}";
        ResponseEntity<String> recusa = putComToken(imovel(a1, emNegociacao), voltarDisponivel, tokenVendedorA);
        assertThat(recusa.getStatusCode().value()).isEqualTo(422);
        assertThat(recusa.getBody()).contains("andamento");

        String novoValor = "{\"identificacao\": \"" + ident + "\", \"valor\": 650000}";
        ResponseEntity<String> edicao = putComToken(imovel(a1, emNegociacao), novoValor, tokenVendedorA);
        assertThat(edicao.getStatusCode().value()).isEqualTo(200);
        assertThat(edicao.getBody()).contains("\"status\":\"em_negociacao\"", "650000");
    }

    @Test
    void adminMudaQualquerStatus() {
        Imovel emNegociacao = cenario.imovel(a1, ImovelStatus.em_negociacao);
        String json = "{\"identificacao\": \"" + emNegociacao.getIdentificacao() + "\", \"status\": \"disponivel\"}";

        ResponseEntity<String> resposta = putComToken(imovel(a1, emNegociacao), json, tokenAdmin);
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        assertThat(resposta.getBody()).contains("\"status\":\"disponivel\"");
    }

    @Test
    void corretorRecebe403EVendedorDeOutraRecebe404() {
        String json = "{\"identificacao\": \"Apto 999\"}";

        assertThat(postComToken(imoveis(a1), json, tokenP).getStatusCode().value()).isEqualTo(403);
        assertThat(postComToken(imoveis(a1), json, tokenVendedorB).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void excluiSoUnidadeSemHistorico() {
        Imovel livre = cenario.imovel(a1, ImovelStatus.disponivel);
        assertThat(deleteComToken(imovel(a1, livre), tokenVendedorA).getStatusCode().value()).isEqualTo(204);

        Imovel comProposta = cenario.imovel(a1, ImovelStatus.em_negociacao);
        cenario.proposta(comProposta, null);
        ResponseEntity<String> recusa = deleteComToken(imovel(a1, comProposta), tokenVendedorA);
        assertThat(recusa.getStatusCode().value()).isEqualTo(422);
        assertThat(recusa.getBody()).contains("1 proposta", "indispon");
    }

    @Test
    void valorNegativoDa400() {
        ResponseEntity<String> resposta =
                postComToken(imoveis(a1), "{\"identificacao\": \"Apto 301\", \"valor\": -10}", tokenVendedorA);

        assertThat(resposta.getStatusCode().value()).isEqualTo(400);
        assertThat(resposta.getBody()).contains("valor");
    }

    // ---------------------------------------------------------------- apoio

    private static String imoveis(Empreendimento e) {
        return "/api/v1/empreendimentos/" + e.getId() + "/imoveis";
    }

    private static String imovel(Empreendimento e, Imovel i) {
        return imoveis(e) + "/" + i.getId();
    }
}
