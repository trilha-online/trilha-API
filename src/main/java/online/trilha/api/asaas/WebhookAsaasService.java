package online.trilha.api.asaas;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import online.trilha.api.aviso.Aviso;
import online.trilha.api.aviso.AvisoGravidade;
import online.trilha.api.aviso.AvisoRepository;
import online.trilha.api.chavepix.AvisosDeChavePix;
import online.trilha.api.repasse.ChavesPix;
import online.trilha.api.negocio.NegocioStatus;
import online.trilha.api.parcela.Parcela;
import online.trilha.api.parcela.ParcelaRepository;
import online.trilha.api.parcela.ParcelaStatus;
import online.trilha.api.parcela.Vencimentos;
import online.trilha.api.repasse.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Os avisos do Asaas — a função asaas_processar_evento do painel (conferida
 * igual à produção) e o aviso no sino da rota /api/asaas/webhook.
 *
 * NUNCA DUAS VEZES: o id do evento é do próprio Asaas, e é a chave da tabela
 * asaas_evento. Aviso repetido (o Asaas reenvia com o mesmo id) responde
 * "repetido" e não mexe em nada.
 *
 * Gravar o evento e processá-lo é UMA transação: se o processamento falha, nada
 * dele fica pela metade, e o evento é gravado à parte com o motivo do erro —
 * como o bloco "exception" da função do painel. O resultado volta como texto,
 * com os mesmos nomes do painel: baixa, apagada, restaurada, alerta, situacao,
 * transferencia_concluida, transferencia_falhou, transferencia_situacao,
 * sem_parcela, sem_lote, ignorado, repetido, invalido, erro.
 */
@Service
public class WebhookAsaasService {

    private static final Logger LOG = LoggerFactory.getLogger(WebhookAsaasService.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final Set<String> ESTORNOS = Set.of("PAYMENT_REFUNDED", "PAYMENT_PARTIALLY_REFUNDED",
            "PAYMENT_CHARGEBACK_REQUESTED", "PAYMENT_CHARGEBACK_DISPUTE", "PAYMENT_RECEIVED_IN_CASH_UNDONE",
            "PAYMENT_REFUND_IN_PROGRESS");

    private final AsaasEventoRepository eventos;
    private final ParcelaRepository parcelas;
    private final RepasseRepository repasses;
    private final RepasseLoteRepository lotes;
    private final AvisoRepository avisos;
    private final AvisosDeChavePix chaves;
    private final TransactionTemplate transacao;

    public WebhookAsaasService(AsaasEventoRepository eventos, ParcelaRepository parcelas, RepasseRepository repasses,
                               RepasseLoteRepository lotes, AvisoRepository avisos, AvisosDeChavePix chaves,
                               PlatformTransactionManager transacoes) {
        this.eventos = eventos;
        this.parcelas = parcelas;
        this.repasses = repasses;
        this.lotes = lotes;
        this.avisos = avisos;
        this.chaves = chaves;
        this.transacao = new TransactionTemplate(transacoes);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Pagamento(String id, String status, String externalReference, String clientPaymentDate,
                            String paymentDate, BigDecimal value, String invoiceUrl) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Transferencia(String id, String status, String failReason, BigDecimal value) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Evento(String id, String event, Pagamento payment, Transferencia transfer) {
    }

    /** Lê o corpo. Corpo que não é JSON devolve vazio (a rota responde 400). */
    public Optional<Evento> ler(String corpo) {
        try {
            return Optional.ofNullable(JSON.readValue(corpo, Evento.class));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    public String processar(Evento e, String corpo) {
        if (e.id() == null || e.event() == null) return "invalido";

        String resultado;
        try {
            resultado = transacao.execute(s -> {
                if (eventos.existsById(e.id())) return "repetido";
                AsaasEvento registro = new AsaasEvento();
                registro.setId(e.id());
                registro.setEvento(e.event());
                registro.setPayload(corpo);
                // O id vem do Asaas (não é gerado aqui): o save devolve OUTRA instância, a que o
                // banco acompanha. As anotações seguintes vão nela, senão se perdem.
                AsaasEvento salvo = eventos.saveAndFlush(registro);

                String r = e.transfer() != null ? transferencia(e) : e.payment() != null ? cobranca(e) : "ignorado";
                if (salvo.getErro() == null) salvo.setErro(erroDe(r));
                salvo.setProcessadoEm(OffsetDateTime.now());
                return r;
            });
        } catch (DataIntegrityViolationException corrida) {
            // O mesmo aviso chegou duas vezes ao mesmo tempo: o outro já gravou.
            return "repetido";
        } catch (RuntimeException falha) {
            LOG.error("Aviso do Asaas {} ({}) não processado", e.id(), e.event(), falha);
            gravarComErro(e, corpo, falha.getMessage());
            resultado = "erro";
        }

        try {
            avisarNoSino(resultado, e);
        } catch (RuntimeException falha) {
            LOG.error("Aviso do sino não gravado para o evento {}", e.id(), falha);
        }

        // O banco recusou depois de aceitar o pedido (chave que não existe, por
        // exemplo): se foi a chave, o dono também fica sabendo.
        if ("transferencia_falhou".equals(resultado) && ChavesPix.ehProblemaDeChave(e.transfer().failReason())) {
            try {
                transacao.executeWithoutResult(s -> lotes.findFirstByAsaasTransferenciaId(e.transfer().id())
                        .ifPresent(l -> chaves.repasseRecusado(l, AvisosDeChavePix.MotivoRecusa.recusada)));
            } catch (RuntimeException falha) {
                LOG.error("Aviso ao dono da chave não gravado para o evento {}", e.id(), falha);
            }
        }
        return resultado;
    }

    // ============================================================ transferências

    private String transferencia(Evento e) {
        Optional<RepasseLote> achado = lotes.findFirstByAsaasTransferenciaId(e.transfer().id());
        if (achado.isEmpty()) return "sem_lote";
        RepasseLote lote = achado.get();
        List<Repasse> doLote = repasses.doLote(lote.getId());

        switch (e.event()) {
            case "TRANSFER_DONE" -> {
                lote.setStatus(LoteStatus.concluido);
                lote.setConcluidoEm(OffsetDateTime.now());
                lote.setAsaasStatus(e.transfer().status());
                lote.setErro(null);
                doLote.forEach(r -> {
                    r.setStatus(RepasseStatus.concluido);
                    r.setConcluidoEm(OffsetDateTime.now());
                    r.setErro(null);
                });
                return "transferencia_concluida";
            }
            case "TRANSFER_FAILED", "TRANSFER_CANCELLED" -> {
                String motivo = e.transfer().failReason() != null && !e.transfer().failReason().isBlank()
                        ? e.transfer().failReason()
                        : "TRANSFER_CANCELLED".equals(e.event()) ? "Transferência cancelada no Asaas (não aprovada?)."
                        : "O banco recusou a transferência.";
                lote.setStatus(LoteStatus.falhou);
                lote.setAsaasStatus(e.transfer().status());
                lote.setErro(motivo);
                doLote.stream().filter(r -> r.getStatus() != RepasseStatus.concluido).forEach(r -> {
                    r.setStatus(RepasseStatus.falhou);
                    r.setErro("ver o lote");
                });
                return "transferencia_falhou";
            }
            default -> {
                lote.setAsaasStatus(e.transfer().status());
                return "transferencia_situacao";
            }
        }
    }

    // ================================================================= cobranças

    private String cobranca(Evento e) {
        Pagamento pay = e.payment();
        Optional<Parcela> achada = acharParcela(pay);
        if (achada.isEmpty()) return "sem_parcela";
        Parcela p = parcelas.travar(achada.get().getId()).orElseThrow();

        String tipo = e.event();
        if (tipo.equals("PAYMENT_RECEIVED") || tipo.equals("PAYMENT_CONFIRMED")) {
            boolean jaPaga = p.getStatus() == ParcelaStatus.paga;
            p.setStatus(ParcelaStatus.paga);
            if (p.getPagoEm() == null) {
                p.setPagoEm(dataDoPagamento(pay).atTime(12, 0).atZone(Vencimentos.BRASILIA).toOffsetDateTime());
            }
            p.setValorPago(pay.value());
            p.setAsaasStatus(pay.status());
            p.setCobrancaErro(null);
            // parcela_move_repasses: paga agora, os repasses ficam prontos para o Pix.
            if (!jaPaga) moverRepasses(p, RepasseStatus.aguardando_pagamento, RepasseStatus.pronto);
            return "baixa";
        }

        if (tipo.equals("PAYMENT_DELETED")) {
            p.setAsaasStatus("DELETED");
            if (p.getStatus() == ParcelaStatus.aberta) {
                p.setAsaasCobrancaId(null);
                p.setAsaasLink(null);
                // Negócio cancelado: foi a própria API que removeu (decisão de 08/dez); não há o que gerar de novo.
                p.setCobrancaErro(p.getNegocio().getStatus() == NegocioStatus.cancelado
                        ? null : "A cobrança foi apagada no Asaas. Pode gerar de novo.");
            } else {
                p.setCobrancaErro("ATENÇÃO: cobrança apagada no Asaas, mas a parcela consta como paga. Conferir.");
            }
            return "apagada";
        }

        if (tipo.equals("PAYMENT_RESTORED")) {
            if (p.getAsaasCobrancaId() == null) p.setAsaasCobrancaId(pay.id());
            if (p.getAsaasLink() == null) p.setAsaasLink(pay.invoiceUrl());
            p.setAsaasStatus(pay.status());
            p.setCobrancaErro(null);
            return "restaurada";
        }

        if (ESTORNOS.contains(tipo)) {
            boolean saiu = repasses.daParcela(p.getId()).stream().anyMatch(r -> r.getLote() != null
                    || r.getStatus() == RepasseStatus.enviado || r.getStatus() == RepasseStatus.concluido);
            if (!saiu && (tipo.equals("PAYMENT_REFUNDED") || tipo.equals("PAYMENT_RECEIVED_IN_CASH_UNDONE"))
                    && p.getStatus() == ParcelaStatus.paga) {
                p.setStatus(ParcelaStatus.aberta);
                p.setPagoEm(null);
                p.setPagoPor(null);
                p.setValorPago(null);
                moverRepasses(p, RepasseStatus.pronto, RepasseStatus.aguardando_pagamento);
            }
            p.setAsaasStatus(pay.status());
            p.setCobrancaErro(saiu
                    ? "ATENÇÃO: " + tipo + " no Asaas e o repasse desta parcela JÁ SAIU (ou está saindo). Conferir com o financeiro."
                    : "ATENÇÃO: " + tipo + " no Asaas. Conferir.");
            return "alerta";
        }

        p.setAsaasStatus(pay.status());
        return "situacao";
    }

    // ================================================================= apoio

    /** A parcela pela cobrança; se não achar, pela referência externa (o id da parcela). */
    private Optional<Parcela> acharParcela(Pagamento pay) {
        Optional<Parcela> achada = pay.id() == null ? Optional.empty() : parcelas.findFirstByAsaasCobrancaId(pay.id());
        if (achada.isEmpty() && pay.externalReference() != null && pay.externalReference().matches("^[0-9a-f-]{36}$")) {
            achada = parcelas.findById(UUID.fromString(pay.externalReference()));
        }
        return achada;
    }

    private static LocalDate dataDoPagamento(Pagamento pay) {
        for (String d : new String[]{pay.clientPaymentDate(), pay.paymentDate()}) {
            if (d != null && !d.isBlank()) return LocalDate.parse(d.substring(0, 10));
        }
        return LocalDate.now(Vencimentos.BRASILIA);
    }

    private void moverRepasses(Parcela p, RepasseStatus de, RepasseStatus para) {
        repasses.daParcela(p.getId()).stream().filter(r -> r.getStatus() == de).forEach(r -> r.setStatus(para));
    }

    /** O que a tabela guarda como erro para os resultados que não acharam a quem aplicar. */
    private static String erroDe(String resultado) {
        return switch (resultado) {
            case "sem_lote" -> "transferência sem lote no MVP";
            case "sem_parcela" -> "cobrança sem parcela no MVP";
            default -> null;
        };
    }

    private void gravarComErro(Evento e, String corpo, String erro) {
        try {
            transacao.executeWithoutResult(s -> {
                if (eventos.existsById(e.id())) return;
                AsaasEvento registro = new AsaasEvento();
                registro.setId(e.id());
                registro.setEvento(e.event());
                registro.setPayload(corpo);
                registro.setErro(erro == null ? "erro sem mensagem" : erro);
                eventos.saveAndFlush(registro);
            });
        } catch (RuntimeException falha) {
            LOG.error("Nem o registro do erro do evento {} foi gravado", e.id(), falha);
            throw falha;
        }
    }

    /** O que do Asaas vale aparecer no sino. Repetido não entra (a chave é o id do evento). */
    private void avisarNoSino(String resultado, Evento e) {
        String chave = "asaas:" + e.id();
        transacao.executeWithoutResult(s -> {
            if (avisos.existsByChave(chave)) return;
            Aviso a = new Aviso();
            a.setChave(chave);
            switch (resultado) {
                case "erro" -> {
                    a.setTipo("asaas");
                    a.setGravidade(AvisoGravidade.problema);
                    a.setTitulo("Aviso do Asaas não processado (" + e.event() + ")");
                    a.setTexto("Ficou gravado com o motivo na tabela asaas_evento. Conferir.");
                }
                case "transferencia_concluida", "transferencia_falhou" -> {
                    Optional<RepasseLote> lote = lotes.findFirstByAsaasTransferenciaId(e.transfer().id());
                    String quem = lote.map(RepasseLote::getNomeBeneficiario).orElse("beneficiário") + " · "
                            + reais(lote.map(RepasseLote::getValor).orElse(e.transfer().value()));
                    boolean falhou = resultado.equals("transferencia_falhou");
                    a.setTipo("repasse");
                    a.setGravidade(falhou ? AvisoGravidade.problema : AvisoGravidade.info);
                    a.setTitulo((falhou ? "Pix de repasse falhou: " : "Pix de repasse concluído: ") + quem);
                    a.setTexto(falhou ? Optional.ofNullable(e.transfer().failReason())
                            .orElse("Corrigir e tentar de novo em Repasses.") : null);
                    a.setLink(falhou ? "/repasses?aba=problema" : "/repasses?aba=concluidos");
                }
                case "baixa", "apagada", "alerta" -> {
                    Optional<Parcela> parcela = acharParcela(e.payment());
                    String qual = parcela.map(p -> (p.getNumero() == 0 ? "ato" : "parcela " + p.getNumero()) + " · "
                            + p.getNegocio().getImovel().getIdentificacao()).orElse("parcela");
                    a.setTipo("cobranca");
                    a.setLink(parcela.map(p -> "/trilhas/" + p.getNegocio().getId()).orElse(null));
                    if (resultado.equals("baixa")) {
                        a.setTitulo("Pagamento recebido: " + qual);
                        a.setTexto(e.payment().value() == null ? null : reais(e.payment().value()));
                    } else {
                        boolean alerta = resultado.equals("alerta");
                        a.setGravidade(alerta ? AvisoGravidade.problema : AvisoGravidade.atencao);
                        a.setTitulo((alerta ? "Estorno ou contestação no Asaas: " : "Cobrança apagada no Asaas: ") + qual);
                        a.setTexto(parcela.map(Parcela::getCobrancaErro).orElse(e.event()));
                    }
                }
                default -> {
                    return;
                }
            }
            avisos.save(a);
        });
    }

    private static String reais(BigDecimal valor) {
        return valor == null ? "" : NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(valor);
    }
}
