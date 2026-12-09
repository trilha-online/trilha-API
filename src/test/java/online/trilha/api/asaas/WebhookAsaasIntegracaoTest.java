package online.trilha.api.asaas;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.aviso.AvisoRepository;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.parcela.Parcela;
import online.trilha.api.parcela.ParcelaRepository;
import online.trilha.api.parcela.ParcelaStatus;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.repasse.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Os avisos do Asaas. Cada teste monta a própria parcela, com cobrança e os dois repasses aguardando. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WebhookAsaasIntegracaoTest extends BaseIntegracaoTest {

    private static final String TOKEN = "token-do-webhook-de-teste";

    @Autowired
    private CenarioDeAcesso cenario;
    @Autowired
    private ParcelaRepository parcelas;
    @Autowired
    private RepasseRepository repasses;
    @Autowired
    private RepasseLoteRepository lotes;
    @Autowired
    private AsaasEventoRepository eventos;
    @Autowired
    private AvisoRepository avisos;

    private Incorporadora incA;
    private Parceiro p;
    private Empreendimento a1;

    @BeforeAll
    void montarCenario() {
        incA = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        p = cenario.corretor(cenario.conta(ContaTipo.parceiro), incA);
        a1 = cenario.empreendimento(incA, true);
    }

    @Test
    void semOTokenCertoNadaELido() {
        String corpo = pagamento("evt_" + UUID.randomUUID(), "PAYMENT_RECEIVED", "pay_x", null);
        assertThat(avisar(corpo, null).getStatusCode().value()).isEqualTo(401);
        assertThat(avisar(corpo, "token-errado").getStatusCode().value()).isEqualTo(401);
        assertThat(avisar("isto nao e json", TOKEN).getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void pagamentoRecebidoDaBaixaLiberaOsRepassesEUmaVezSo() {
        Parcela parcela = parcelaCobrada();
        String id = "evt_" + UUID.randomUUID();
        String corpo = pagamento(id, "PAYMENT_RECEIVED", parcela.getAsaasCobrancaId(), null);

        ResponseEntity<String> resposta = avisar(corpo, TOKEN);

        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        assertThat(resposta.getBody()).contains("\"resultado\":\"baixa\"");
        Parcela paga = parcelas.findById(parcela.getId()).orElseThrow();
        assertThat(paga.getStatus()).isEqualTo(ParcelaStatus.paga);
        assertThat(paga.getValorPago()).isEqualByComparingTo("6192.60");
        // Pago em 12/05/2031, ao meio-dia de Brasília.
        assertThat(paga.getPagoEm().withOffsetSameInstant(ZoneOffset.ofHours(-3)))
                .isEqualTo(OffsetDateTime.of(2031, 5, 12, 12, 0, 0, 0, ZoneOffset.ofHours(-3)));
        assertThat(repasses.daParcela(parcela.getId())).extracting(Repasse::getStatus).containsOnly(RepasseStatus.pronto);
        assertThat(eventos.findById(id).orElseThrow().getProcessadoEm()).isNotNull();
        assertThat(avisos.existsByChave("asaas:" + id)).isTrue();

        // O Asaas reenvia o mesmo aviso: nada muda.
        assertThat(avisar(corpo, TOKEN).getBody()).contains("\"resultado\":\"repetido\"");
    }

    @Test
    void achaAParcelaPelaReferenciaQuandoACobrancaNaoEstaGravada() {
        Parcela parcela = parcelaCobrada();
        String corpo = pagamento("evt_" + UUID.randomUUID(), "PAYMENT_CONFIRMED", "pay_desconhecida",
                parcela.getId().toString());

        assertThat(avisar(corpo, TOKEN).getBody()).contains("\"resultado\":\"baixa\"");
        assertThat(parcelas.findById(parcela.getId()).orElseThrow().getStatus()).isEqualTo(ParcelaStatus.paga);
    }

    @Test
    void cobrancaApagadaNoAsaasLiberaGerarDeNovo() {
        Parcela parcela = parcelaCobrada();

        assertThat(avisar(pagamento("evt_" + UUID.randomUUID(), "PAYMENT_DELETED", parcela.getAsaasCobrancaId(), null),
                TOKEN).getBody()).contains("\"resultado\":\"apagada\"");

        Parcela depois = parcelas.findById(parcela.getId()).orElseThrow();
        assertThat(depois.getAsaasCobrancaId()).isNull();
        assertThat(depois.getAsaasStatus()).isEqualTo("DELETED");
        assertThat(depois.getCobrancaErro()).contains("Pode gerar de novo");
    }

    @Test
    void estornoAntesDoRepasseReabreAParcelaEDepoisSoAlerta() {
        Parcela antes = parcelaCobrada();
        avisar(pagamento("evt_" + UUID.randomUUID(), "PAYMENT_RECEIVED", antes.getAsaasCobrancaId(), null), TOKEN);
        assertThat(avisar(pagamento("evt_" + UUID.randomUUID(), "PAYMENT_REFUNDED", antes.getAsaasCobrancaId(), null),
                TOKEN).getBody()).contains("\"resultado\":\"alerta\"");
        Parcela reaberta = parcelas.findById(antes.getId()).orElseThrow();
        assertThat(reaberta.getStatus()).isEqualTo(ParcelaStatus.aberta);
        assertThat(repasses.daParcela(antes.getId())).extracting(Repasse::getStatus)
                .containsOnly(RepasseStatus.aguardando_pagamento);

        Parcela depois = parcelaCobrada();
        avisar(pagamento("evt_" + UUID.randomUUID(), "PAYMENT_RECEIVED", depois.getAsaasCobrancaId(), null), TOKEN);
        Repasse saiu = repasses.daParcela(depois.getId()).get(0);
        saiu.setStatus(RepasseStatus.enviado);
        repasses.saveAndFlush(saiu);
        avisar(pagamento("evt_" + UUID.randomUUID(), "PAYMENT_REFUNDED", depois.getAsaasCobrancaId(), null), TOKEN);
        Parcela continuaPaga = parcelas.findById(depois.getId()).orElseThrow();
        assertThat(continuaPaga.getStatus()).isEqualTo(ParcelaStatus.paga);
        assertThat(continuaPaga.getCobrancaErro()).contains("SAIU");
    }

    @Test
    void cobrancaQueNaoEDoSistemaFicaRegistrada() {
        String id = "evt_" + UUID.randomUUID();
        assertThat(avisar(pagamento(id, "PAYMENT_RECEIVED", "pay_de_outro_sistema", null), TOKEN).getBody())
                .contains("\"resultado\":\"sem_parcela\"");
        assertThat(eventos.findById(id).orElseThrow().getErro()).contains("sem parcela");
    }

    @Test
    void transferenciaConcluidaOuRecusadaAtualizaOLoteEOsRepasses() {
        Parcela parcela = parcelaCobrada();
        Repasse doCorretor = repasses.daParcela(parcela.getId()).stream()
                .filter(r -> r.getBeneficiario() == RepasseBeneficiario.corretor).findFirst().orElseThrow();
        RepasseLote lote = cenario.lote(incA, p, doCorretor);
        lote.setStatus(LoteStatus.enviado);
        lote.setConcluidoEm(null);
        lote.setAsaasTransferenciaId("tra_" + UUID.randomUUID());
        lote = lotes.saveAndFlush(lote);

        avisar(transferencia("evt_" + UUID.randomUUID(), "TRANSFER_FAILED", lote.getAsaasTransferenciaId(),
                "Chave Pix inexistente"), TOKEN);
        RepasseLote falhou = lotes.findById(lote.getId()).orElseThrow();
        assertThat(falhou.getStatus()).isEqualTo(LoteStatus.falhou);
        assertThat(falhou.getErro()).isEqualTo("Chave Pix inexistente");
        assertThat(repasses.findById(doCorretor.getId()).orElseThrow().getStatus()).isEqualTo(RepasseStatus.falhou);
        // Foi a chave: o dono do Pix também fica sabendo, no sino dele.
        assertThat(avisos.existsByChave("pix-recusada-dono:" + lote.getId())).isTrue();

        assertThat(avisar(transferencia("evt_" + UUID.randomUUID(), "TRANSFER_DONE", lote.getAsaasTransferenciaId(), null),
                TOKEN).getBody()).contains("transferencia_concluida");
        assertThat(lotes.findById(lote.getId()).orElseThrow().getStatus()).isEqualTo(LoteStatus.concluido);
        assertThat(repasses.findById(doCorretor.getId()).orElseThrow().getStatus()).isEqualTo(RepasseStatus.concluido);
    }

    // ---------------------------------------------------------------- apoio

    /** Parcela aberta, com cobrança no Asaas e os repasses do vendedor e do corretor aguardando. */
    private Parcela parcelaCobrada() {
        Negocio n = cenario.emTrilha(cenario.negocio(cenario.proposta(cenario.imovel(a1, ImovelStatus.em_trilha), p)));
        Parcela parcela = cenario.parcela(n, 2, false);
        parcela.setAsaasCobrancaId("pay_" + UUID.randomUUID());
        parcela = parcelas.saveAndFlush(parcela);
        cenario.repasse(parcela, null, "5500.00", RepasseStatus.aguardando_pagamento);
        cenario.repasse(parcela, p, "450.00", RepasseStatus.aguardando_pagamento);
        return parcela;
    }

    private static String pagamento(String id, String evento, String cobranca, String referencia) {
        return "{\"id\": \"" + id + "\", \"event\": \"" + evento + "\", \"payment\": {\"id\": \"" + cobranca + "\", "
                + "\"status\": \"RECEIVED\", \"value\": 6192.60, \"clientPaymentDate\": \"2031-05-12\""
                + (referencia == null ? "" : ", \"externalReference\": \"" + referencia + "\"") + "}}";
    }

    private static String transferencia(String id, String evento, String transferencia, String motivo) {
        return "{\"id\": \"" + id + "\", \"event\": \"" + evento + "\", \"transfer\": {\"id\": \"" + transferencia
                + "\", \"status\": \"DONE\", \"value\": 450.00"
                + (motivo == null ? "" : ", \"failReason\": \"" + motivo + "\"") + "}}";
    }

    private ResponseEntity<String> avisar(String corpo, String token) {
        var pedido = api.post().uri("/api/v1/asaas/webhook").contentType(MediaType.APPLICATION_JSON).body(corpo);
        if (token != null) pedido = pedido.header("asaas-access-token", token);
        return pedido.retrieve().toEntity(String.class);
    }
}
