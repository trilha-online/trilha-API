package online.trilha.api.rotina;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.aviso.AvisoRepository;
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
import online.trilha.api.parcela.Parcela;
import online.trilha.api.parcela.ParcelaRepository;
import online.trilha.api.parceiro.Parceiro;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A rotina diária de cobrança, rodada pela rota manual com a data simulada (o
 * Asaas está em sandbox nos testes). As parcelas do teste vencem em maio de
 * 2031, longe de qualquer outra do banco; o "hoje" simulado é 03/05/2031.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RotinaCobrancaIntegracaoTest extends BaseIntegracaoTest {

    private static final LocalDate HOJE = LocalDate.of(2031, 5, 3);
    private static final String ROTA = "/api/v1/rotinas/cobranca?data=2031-05-03";

    @Autowired
    private CenarioDeAcesso cenario;
    @Autowired
    private ParcelaRepository parcelas;
    @Autowired
    private NegocioRepository negocios;
    @Autowired
    private ConfigFinanceiroRepository config;
    @Autowired
    private RotinaExecucaoRepository execucoes;
    @Autowired
    private AvisoRepository avisos;
    @Autowired
    private AsaasDeTeste asaas;

    private String tokenAdmin, tokenVendedor;
    private Parceiro p;
    private Empreendimento a1;

    @BeforeAll
    void montarCenario() {
        Conta vendedor = cenario.conta(ContaTipo.incorporadora);
        Incorporadora incA = cenario.incorporadora(vendedor);
        p = cenario.corretor(cenario.conta(ContaTipo.parceiro), incA);
        a1 = cenario.empreendimento(incA, true);
        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
        tokenVendedor = cenario.token(vendedor);
    }

    @AfterEach
    void voltarAConfiguracao() {
        ConfigFinanceiro cfg = config.findById(true).orElseThrow();
        cfg.setCobrancaLigada(false);
        cfg.setAsaasAmbiente(AsaasAmbiente.sandbox);
        config.saveAndFlush(cfg);
    }

    @Test
    void cobraODoMesENaoMexeNoQueNaoEDaRotina() {
        ligar();
        Parcela doMes = parcela(true, LocalDate.of(2031, 5, 10));
        Parcela naoLiberada = parcela(false, LocalDate.of(2031, 5, 10));
        Parcela doMesQueVem = parcela(true, LocalDate.of(2031, 6, 10));
        Parcela semDivisao = parcela(true, LocalDate.of(2031, 5, 10));
        semDivisao.setValorVendedor(null);
        semDivisao.setValorCorretores(null);
        semDivisao.setValorTrilha(null);
        parcelas.saveAndFlush(semDivisao);

        ResponseEntity<String> rodou = postComToken(ROTA, null, tokenAdmin);

        assertThat(rodou.getStatusCode().value()).as(rodou.getBody()).isEqualTo(200);
        assertThat(rodou.getBody()).contains("\"ligada\":true", "\"data\":\"2031-05-03\"");
        assertThat(cobrancaDe(doMes)).startsWith("pay_");
        assertThat(cobrancaDe(naoLiberada)).isNull();
        assertThat(cobrancaDe(doMesQueVem)).isNull();
        assertThat(cobrancaDe(semDivisao)).isNull();

        // Rodar de novo não cria nada de novo.
        postComToken(ROTA, null, tokenAdmin);
        assertThat(asaas.quantasCriadasPara(doMes.getId().toString())).isEqualTo(1);
    }

    @Test
    void falhaEVencidaSemCobrancaViramAvisoNoSino() {
        ligar();
        parcela(true, LocalDate.of(2031, 5, 12));
        parcela(true, LocalDate.of(2031, 4, 20));
        long avisosAntes = avisos.count();
        asaas.falharCom("Cliente sem CPF no Asaas");

        ResponseEntity<String> rodou = postComToken(ROTA, null, tokenAdmin);

        assertThat(rodou.getBody()).contains("Cliente sem CPF no Asaas", "2031-04-20");
        assertThat(avisos.count()).isEqualTo(avisosAntes + 1);
        assertThat(avisos.findAll()).anySatisfy(a -> {
            assertThat(a.getTitulo()).contains("03/05/2031");
            assertThat(a.getTexto()).contains("venceram sem cobran", "venceu 20/04/2031");
        });
    }

    @Test
    void desligadaSoRegistraQueRodou() {
        Parcela doMes = parcela(true, LocalDate.of(2031, 5, 15));
        long execucoesAntes = execucoes.count();

        ResponseEntity<String> rodou = postComToken(ROTA, null, tokenAdmin);

        assertThat(rodou.getBody()).contains("\"ligada\":false");
        assertThat(cobrancaDe(doMes)).isNull();
        assertThat(execucoes.count()).isEqualTo(execucoesAntes + 1);
        assertThat(execucoes.findAll()).anySatisfy(e -> {
            assertThat(e.getDataRef()).isEqualTo(HOJE);
            assertThat(e.getTerminouEm()).isNotNull();
        });
    }

    @Test
    void soATrilhaRodaEDataSimuladaSoNoSandbox() {
        assertThat(postComToken(ROTA, null, tokenVendedor).getStatusCode().value()).isEqualTo(403);

        ConfigFinanceiro cfg = config.findById(true).orElseThrow();
        cfg.setAsaasAmbiente(AsaasAmbiente.producao);
        config.saveAndFlush(cfg);
        assertThat(postComToken(ROTA, null, tokenAdmin).getBody()).contains("modo de teste");
    }

    // ---------------------------------------------------------------- apoio

    private void ligar() {
        ConfigFinanceiro cfg = config.findById(true).orElseThrow();
        cfg.setCobrancaLigada(true);
        config.saveAndFlush(cfg);
    }

    /** Parcela aberta e dividida de um negócio em trilha (liberado ou não para cobrança). */
    private Parcela parcela(boolean liberado, LocalDate vencimento) {
        Negocio n = cenario.emTrilha(cenario.negocio(cenario.proposta(cenario.imovel(a1, ImovelStatus.em_trilha), p)));
        n.setCobrancaAutomatica(liberado);
        n = negocios.saveAndFlush(n);
        Parcela parcela = cenario.parcela(n, 2, false);
        parcela.setVencimento(vencimento);
        return parcelas.saveAndFlush(parcela);
    }

    private String cobrancaDe(Parcela parcela) {
        return parcelas.findById(parcela.getId()).orElseThrow().getAsaasCobrancaId();
    }
}
