package online.trilha.api.parcela;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.comprador.CompradorRepository;
import online.trilha.api.configfinanceiro.AsaasAmbiente;
import online.trilha.api.configfinanceiro.ConfigFinanceiro;
import online.trilha.api.configfinanceiro.ConfigFinanceiroRepository;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.infra.asaas.AsaasDeTeste;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioRepository;
import online.trilha.api.parceiro.Parceiro;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A cobrança no Asaas, com o Asaas de mentira. Cada teste monta um negócio em
 * trilha da incorporadora A, com corretor principal P, e uma parcela aberta,
 * dividida, vencendo no futuro.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CobrancaIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;
    @Autowired
    private ParcelaRepository parcelas;
    @Autowired
    private NegocioRepository negocios;
    @Autowired
    private CompradorRepository compradores;
    @Autowired
    private ConfigFinanceiroRepository config;
    @Autowired
    private AsaasDeTeste asaas;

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
    void geraACobrancaUmaVezSoEGuardaOClienteDoComprador() {
        Parcela parcela = parcelaParaCobrar();

        ResponseEntity<String> gerada = cobrar(parcela, tokenAdmin);
        assertThat(gerada.getStatusCode().value()).as(gerada.getBody()).isEqualTo(200);
        assertThat(gerada.getBody()).contains("https://sandbox.asaas.test/i/pay_");

        Parcela depois = parcelas.findById(parcela.getId()).orElseThrow();
        assertThat(depois.getAsaasCobrancaId()).startsWith("pay_");
        assertThat(depois.getCobrancaGeradaEm()).isNotNull();
        Negocio n = negocios.findById(parcela.getNegocio().getId()).orElseThrow();
        assertThat(compradores.findById(n.getComprador().getId()).orElseThrow().getAsaasClienteId()).startsWith("cus_");

        // Segundo clique: a mesma cobrança, nada novo no Asaas.
        assertThat(cobrar(parcela, tokenAdmin).getBody()).contains(depois.getAsaasLink());
        assertThat(asaas.quantasCriadasPara(parcela.getId().toString())).isEqualTo(1);
    }

    @Test
    void asTravasDaCobranca() {
        Parcela paga = parcelaParaCobrar();
        paga.setStatus(ParcelaStatus.paga);
        paga.setPagoEm(java.time.OffsetDateTime.now());
        parcelas.saveAndFlush(paga);
        assertThat(cobrar(paga, tokenAdmin).getBody()).contains("paga");

        Parcela semDivisao = parcelaParaCobrar();
        semDivisao.setValorVendedor(null);
        semDivisao.setValorCorretores(null);
        semDivisao.setValorTrilha(null);
        parcelas.saveAndFlush(semDivisao);
        assertThat(cobrar(semDivisao, tokenAdmin).getBody()).contains("divis");

        Parcela vencida = parcelaParaCobrar();
        vencida.setVencimento(LocalDate.now().minusDays(3));
        parcelas.saveAndFlush(vencida);
        assertThat(cobrar(vencida, tokenAdmin).getBody()).contains("vencimento");

        Negocio noFechamento = cenario.negocio(cenario.proposta(cenario.imovel(a1, ImovelStatus.em_negociacao), p));
        assertThat(cobrar(cenario.parcela(noFechamento, 2, false), tokenAdmin).getBody()).contains("andamento");
    }

    @Test
    void naContaRealSoCobraNegocioLiberado() {
        Parcela parcela = parcelaParaCobrar();
        ConfigFinanceiro cfg = config.findById(true).orElseThrow();
        cfg.setAsaasAmbiente(AsaasAmbiente.producao);
        config.saveAndFlush(cfg);
        try {
            assertThat(cobrar(parcela, tokenAdmin).getBody()).contains("liberada");

            String rota = "/api/v1/negocios/" + parcela.getNegocio().getId() + "/cobranca-automatica";
            assertThat(putComToken(rota, "{\"ligar\": true}", tokenVendedorA).getStatusCode().value()).isEqualTo(403);
            assertThat(putComToken(rota, "{\"ligar\": true}", tokenAdmin).getStatusCode().value()).isEqualTo(204);

            assertThat(cobrar(parcela, tokenAdmin).getStatusCode().value()).isEqualTo(200);
        } finally {
            cfg = config.findById(true).orElseThrow();
            cfg.setAsaasAmbiente(AsaasAmbiente.sandbox);
            config.saveAndFlush(cfg);
        }
    }

    @Test
    void falhaDoAsaasFicaRegistradaNaParcela() {
        Parcela parcela = parcelaParaCobrar();
        asaas.falharCom("CPF inválido para o Asaas");

        ResponseEntity<String> falhou = cobrar(parcela, tokenAdmin);

        assertThat(falhou.getStatusCode().value()).isEqualTo(502);
        assertThat(falhou.getBody()).contains("CPF");
        Parcela depois = parcelas.findById(parcela.getId()).orElseThrow();
        assertThat(depois.getAsaasCobrancaId()).isNull();
        assertThat(depois.getCobrancaErro()).contains("CPF");
    }

    @Test
    void soATrilhaCobra() {
        Parcela parcela = parcelaParaCobrar();

        assertThat(cobrar(parcela, tokenVendedorA).getStatusCode().value()).isEqualTo(403);
        assertThat(cobrar(parcela, tokenPrincipal).getStatusCode().value()).isEqualTo(403);
        assertThat(cobrar(parcela, tokenVendedorB).getStatusCode().value()).isEqualTo(404);
        assertThat(parcelas.findById(parcela.getId()).orElseThrow().getAsaasCobrancaId()).isNull();
    }

    @Test
    void cancelarONegocioCancelaAsCobrancasEmAbertoNoAsaas() {
        Parcela aberta = parcelaParaCobrar();
        Negocio n = negocios.findById(aberta.getNegocio().getId()).orElseThrow();
        Parcela outra = cenario.parcela(n, 4, false);
        Parcela paga = cenario.parcela(n, 2, false);
        cobrar(aberta, tokenAdmin);
        cobrar(outra, tokenAdmin);
        cobrar(paga, tokenAdmin);
        paga = parcelas.findById(paga.getId()).orElseThrow();
        paga.setStatus(ParcelaStatus.paga);
        paga.setPagoEm(java.time.OffsetDateTime.now());
        parcelas.saveAndFlush(paga);
        // O Asaas recusa cancelar a "outra" (ex.: o comprador pagou lá agora há pouco).
        asaas.recusarCancelar(parcelas.findById(outra.getId()).orElseThrow().getAsaasCobrancaId());

        ResponseEntity<String> cancelado = postComToken("/api/v1/negocios/" + n.getId() + "/cancelar",
                "{\"motivo\": \"Desistiu\", \"destino\": \"disponivel\"}", tokenAdmin);

        assertThat(cancelado.getStatusCode().value()).as(cancelado.getBody()).isEqualTo(200);
        Parcela abertaDepois = parcelas.findById(aberta.getId()).orElseThrow();
        assertThat(asaas.cancelada(abertaDepois.getAsaasCobrancaId())).isTrue();
        assertThat(abertaDepois.getAsaasStatus()).isEqualTo("DELETED");
        assertThat(parcelas.findById(outra.getId()).orElseThrow().getCobrancaErro()).contains("cancelar a cobran");
        assertThat(asaas.cancelada(paga.getAsaasCobrancaId())).isFalse();
    }

    // ---------------------------------------------------------------- apoio

    /** Negócio em trilha com uma parcela aberta, dividida, vencendo daqui a 3 meses. */
    private Parcela parcelaParaCobrar() {
        Negocio n = cenario.emTrilha(cenario.negocio(cenario.proposta(cenario.imovel(a1, ImovelStatus.em_trilha), p)));
        return cenario.parcela(n, 3, false);
    }

    private ResponseEntity<String> cobrar(Parcela parcela, String token) {
        return postComToken("/api/v1/parcelas/" + parcela.getId() + "/cobranca", null, token);
    }
}
