package online.trilha.api.parcela;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioRepository;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.repasse.Repasse;
import online.trilha.api.repasse.RepasseRepository;
import online.trilha.api.repasse.RepasseStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pagamento manual das parcelas. Cada teste monta um negócio em trilha da
 * incorporadora A, com corretor principal P, e uma parcela aberta com o repasse
 * do vendedor e o do corretor aguardando o pagamento.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PagamentoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;
    @Autowired
    private ParcelaRepository parcelas;
    @Autowired
    private RepasseRepository repasses;
    @Autowired
    private NegocioRepository negocios;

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
    void pagarLiberaOsRepassesEDesfazerDevolve() {
        Parcela parcela = parcelaAberta(false);

        ResponseEntity<String> paga = acao(parcela, "pagar", tokenAdmin);
        assertThat(paga.getStatusCode().value()).as(paga.getBody()).isEqualTo(200);
        Parcela depois = parcelas.findById(parcela.getId()).orElseThrow();
        assertThat(depois.getStatus()).isEqualTo(ParcelaStatus.paga);
        assertThat(depois.getPagoEm()).isNotNull();
        assertThat(statusDosRepasses(parcela)).containsOnly(RepasseStatus.pronto);

        assertThat(acao(parcela, "pagar", tokenAdmin).getStatusCode().value()).isEqualTo(422);

        assertThat(acao(parcela, "desfazer-pagamento", tokenAdmin).getStatusCode().value()).isEqualTo(200);
        assertThat(parcelas.findById(parcela.getId()).orElseThrow().getStatus()).isEqualTo(ParcelaStatus.aberta);
        assertThat(statusDosRepasses(parcela)).containsOnly(RepasseStatus.aguardando_pagamento);
        assertThat(acao(parcela, "desfazer-pagamento", tokenAdmin).getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void repasseQueJaSaiuNumLoteNaoVoltaAoDesfazer() {
        Parcela parcela = parcelaAberta(false);
        acao(parcela, "pagar", tokenAdmin);
        Repasse enviado = repasses.daParcela(parcela.getId()).get(0);
        enviado.setStatus(RepasseStatus.enviado);
        repasses.saveAndFlush(enviado);

        acao(parcela, "desfazer-pagamento", tokenAdmin);

        assertThat(repasses.findById(enviado.getId()).orElseThrow().getStatus()).isEqualTo(RepasseStatus.enviado);
    }

    @Test
    void noSistemaAntigoARepasseECanceladoEVoltaAoDesfazer() {
        Parcela parcela = parcelaAberta(true);

        ResponseEntity<String> paga = acao(parcela, "pagar-no-sistema-antigo", tokenAdmin);
        assertThat(paga.getStatusCode().value()).as(paga.getBody()).isEqualTo(200);
        Parcela depois = parcelas.findById(parcela.getId()).orElseThrow();
        assertThat(depois.getStatus()).isEqualTo(ParcelaStatus.paga);
        assertThat(depois.isPagaNoSistemaAntigo()).isTrue();
        assertThat(statusDosRepasses(parcela)).containsOnly(RepasseStatus.cancelado);

        assertThat(acao(parcela, "desfazer-pagamento", tokenAdmin).getStatusCode().value()).isEqualTo(200);
        Parcela desfeita = parcelas.findById(parcela.getId()).orElseThrow();
        assertThat(desfeita.getStatus()).isEqualTo(ParcelaStatus.aberta);
        assertThat(desfeita.isPagaNoSistemaAntigo()).isFalse();
        assertThat(statusDosRepasses(parcela)).containsOnly(RepasseStatus.aguardando_pagamento);
        assertThat(repasses.daParcela(parcela.getId())).allSatisfy(r -> assertThat(r.getErro()).isNull());
    }

    @Test
    void sistemaAntigoSoParaNegocioMarcadoEParcelaSemCobranca() {
        assertThat(acao(parcelaAberta(false), "pagar-no-sistema-antigo", tokenAdmin).getBody())
                .contains("sistema antigo");

        Parcela comCobranca = parcelaAberta(true);
        comCobranca.setAsaasCobrancaId("pay_teste_" + comCobranca.getId());
        parcelas.saveAndFlush(comCobranca);
        assertThat(acao(comCobranca, "pagar-no-sistema-antigo", tokenAdmin).getBody()).contains("Asaas");
    }

    @Test
    void soATrilhaRegistraPagamento() {
        Parcela parcela = parcelaAberta(true);

        assertThat(acao(parcela, "pagar", tokenVendedorA).getStatusCode().value()).isEqualTo(403);
        assertThat(acao(parcela, "pagar", tokenPrincipal).getStatusCode().value()).isEqualTo(403);
        assertThat(acao(parcela, "pagar-no-sistema-antigo", tokenVendedorA).getStatusCode().value()).isEqualTo(403);
        assertThat(acao(parcela, "pagar", tokenVendedorB).getStatusCode().value()).isEqualTo(404);
        assertThat(parcelas.findById(parcela.getId()).orElseThrow().getStatus()).isEqualTo(ParcelaStatus.aberta);
    }

    // ---------------------------------------------------------------- apoio

    /** Negócio em trilha com uma parcela aberta e os dois repasses aguardando. */
    private Parcela parcelaAberta(boolean doSistemaAntigo) {
        Negocio n = cenario.emTrilha(cenario.negocio(cenario.proposta(cenario.imovel(a1, ImovelStatus.em_trilha), p)));
        if (doSistemaAntigo) {
            n.setDoSistemaAntigo(true);
            n = negocios.saveAndFlush(n);
        }
        Parcela parcela = cenario.parcela(n, 3, false);
        cenario.repasse(parcela, null, "5500.00", RepasseStatus.aguardando_pagamento);
        cenario.repasse(parcela, p, "450.00", RepasseStatus.aguardando_pagamento);
        return parcela;
    }

    private java.util.List<RepasseStatus> statusDosRepasses(Parcela parcela) {
        return repasses.daParcela(parcela.getId()).stream().map(Repasse::getStatus).toList();
    }

    private ResponseEntity<String> acao(Parcela parcela, String acao, String token) {
        return postComToken("/api/v1/parcelas/" + parcela.getId() + "/" + acao, null, token);
    }
}
