package online.trilha.api.negocio;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelRepository;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.proposta.Proposta;
import online.trilha.api.proposta.PropostaRepository;
import online.trilha.api.proposta.PropostaStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/** Cancelar o negócio: negócio, proposta e unidade juntos, numa transação. Só a Trilha. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CancelamentoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;
    @Autowired
    private NegocioRepository negocios;
    @Autowired
    private PropostaRepository propostas;
    @Autowired
    private ImovelRepository imoveis;

    private String tokenAdmin, tokenVendedorA, tokenVendedorB, tokenPrincipal;
    private Parceiro p;
    private Empreendimento a1;

    @BeforeAll
    void montarCenario() {
        Conta vendedorA = cenario.conta(ContaTipo.incorporadora);
        Conta vendedorB = cenario.conta(ContaTipo.incorporadora);
        Conta contaP = cenario.conta(ContaTipo.parceiro);
        Incorporadora incA = cenario.incorporadora(vendedorA);
        cenario.incorporadora(vendedorB);
        p = cenario.corretor(contaP, incA);
        a1 = cenario.empreendimento(incA, true);

        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
        tokenVendedorA = cenario.token(vendedorA);
        tokenVendedorB = cenario.token(vendedorB);
        tokenPrincipal = cenario.token(contaP);
    }

    @Test
    void cancelarLevaAPropostaJuntoEDevolveAUnidade() {
        Negocio n = negocio();

        ResponseEntity<String> resposta = cancelar(n, "{\"motivo\": \" Credito reprovado \", \"destino\": \"disponivel\"}", tokenAdmin);

        assertThat(resposta.getStatusCode().value()).as(resposta.getBody()).isEqualTo(200);
        assertThat(resposta.getBody()).contains("\"status\":\"cancelado\"");
        Negocio depois = negocios.findById(n.getId()).orElseThrow();
        assertThat(depois.getCanceladoMotivo()).isEqualTo("Credito reprovado");
        assertThat(depois.getCanceladoEm()).isNotNull();
        Proposta proposta = propostas.findById(n.getProposta().getId()).orElseThrow();
        assertThat(proposta.getStatus()).isEqualTo(PropostaStatus.cancelada);
        assertThat(proposta.getMotivoDecisao()).isEqualTo("Credito reprovado");
        assertThat(statusDoImovel(n)).isEqualTo(ImovelStatus.disponivel);
    }

    @Test
    void aUnidadePodeSairDoEstoqueENaTrilhaTambemSeCancela() {
        Negocio naTrilha = cenario.emTrilha(negocio());

        assertThat(cancelar(naTrilha, "{\"motivo\": \"Desistiu\", \"destino\": \"indisponivel\"}", tokenAdmin)
                .getStatusCode().value()).isEqualTo(200);
        assertThat(statusDoImovel(naTrilha)).isEqualTo(ImovelStatus.indisponivel);
    }

    @Test
    void motivoEDestinoSaoObrigatorios() {
        Negocio n = negocio();

        assertThat(cancelar(n, "{\"motivo\": \"  \", \"destino\": \"disponivel\"}", tokenAdmin).getBody())
                .contains("motivo");
        assertThat(cancelar(n, "{\"motivo\": \"Desistiu\"}", tokenAdmin).getBody()).contains("destino");
        assertThat(cancelar(n, "{\"motivo\": \"Desistiu\", \"destino\": \"reservado\"}", tokenAdmin)
                .getStatusCode().value()).isEqualTo(400);
        assertThat(negocios.findById(n.getId()).orElseThrow().getStatus()).isEqualTo(NegocioStatus.em_fechamento);
    }

    @Test
    void naoCancelaDuasVezesNemNegocioQuitado() {
        Negocio cancelado = cenario.cancelar(negocio(), "Desistiu");
        assertThat(cancelar(cancelado, "{\"motivo\": \"De novo\", \"destino\": \"disponivel\"}", tokenAdmin).getBody())
                .contains("cancelado");

        Negocio quitado = negocio();
        quitado.setStatus(NegocioStatus.quitado);
        negocios.saveAndFlush(quitado);
        assertThat(cancelar(quitado, "{\"motivo\": \"Erro\", \"destino\": \"disponivel\"}", tokenAdmin).getBody())
                .contains("quitado");
    }

    @Test
    void soATrilhaCancela() {
        Negocio n = negocio();
        String json = "{\"motivo\": \"Desistiu\", \"destino\": \"disponivel\"}";

        assertThat(cancelar(n, json, tokenVendedorA).getStatusCode().value()).isEqualTo(403);
        assertThat(cancelar(n, json, tokenPrincipal).getStatusCode().value()).isEqualTo(403);
        assertThat(cancelar(n, json, tokenVendedorB).getStatusCode().value()).isEqualTo(404);
        assertThat(negocios.findById(n.getId()).orElseThrow().getStatus()).isEqualTo(NegocioStatus.em_fechamento);
        assertThat(statusDoImovel(n)).isEqualTo(ImovelStatus.em_negociacao);
    }

    // ---------------------------------------------------------------- apoio

    private Negocio negocio() {
        Proposta proposta = cenario.proposta(cenario.imovel(a1, ImovelStatus.em_negociacao), p);
        return cenario.negocio(proposta);
    }

    private ImovelStatus statusDoImovel(Negocio n) {
        return imoveis.findById(n.getImovel().getId()).orElseThrow().getStatus();
    }

    private ResponseEntity<String> cancelar(Negocio n, String json, String token) {
        return postComToken("/api/v1/negocios/" + n.getId() + "/cancelar", json, token);
    }
}
