package online.trilha.api.repasse;

import online.trilha.api.aviso.Aviso;
import online.trilha.api.aviso.AvisoGravidade;
import online.trilha.api.aviso.AvisoRepository;
import online.trilha.api.configfinanceiro.AsaasAmbiente;
import online.trilha.api.infra.asaas.AsaasException;
import online.trilha.api.infra.asaas.ClienteAsaas;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Enviar um lote de repasse ao Asaas — o lib/repasse.ts do painel.
 *
 * A REGRA DE OURO: PAGAR DUAS VEZES É PIOR DO QUE ATRASAR.
 *   1. TRAVA. O lote só sai de "preparado"/"falhou" para "enviando" com a linha
 *      travada. Se outra execução chegou antes, esta desiste.
 *   2. CHAVE. Lida AGORA do cadastro e gravada no lote antes do pedido (o lote
 *      que falha diz para qual chave tentou). Sem chave, ou em formato que não
 *      dá para reconhecer: "falhou", sem nem chamar o Asaas.
 *   3. PEDIDO. O Asaas respondeu:
 *        sim         → "enviado" (esperando a aprovação por SMS no Asaas)
 *        recusou     → "falhou" com o motivo (4xx: certeza de que não criou)
 *        sem certeza → "verificar": uma PESSOA confere no Asaas se a
 *                      transferência existe antes de nova tentativa.
 *      Nada sai de "verificar" sozinho. Se a transferência foi criada e a
 *      gravação aqui falhou, o lote fica "enviando" — nunca será reenviado sozinho.
 *
 * Problema de chave é o único que o dono resolve: ele é avisado no sino dele
 * (o WhatsApp entra no Sprint 7).
 */
@Component
public class EnvioDeLote {

    private static final Logger LOG = LoggerFactory.getLogger(EnvioDeLote.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    public enum Situacao { enviado, falhou, verificar, indisponivel }

    public record Resultado(Situacao situacao, String nome, BigDecimal valor, String erro) {
        public boolean ok() {
            return situacao == Situacao.enviado;
        }
    }

    private final RepasseLoteRepository lotes;
    private final RepasseRepository repasses;
    private final MontagemDeLotes montagem;
    private final AvisoRepository avisos;
    private final ClienteAsaas asaas;
    private final TransactionTemplate transacao;

    public EnvioDeLote(RepasseLoteRepository lotes, RepasseRepository repasses, MontagemDeLotes montagem,
                       AvisoRepository avisos, ClienteAsaas asaas, PlatformTransactionManager transacoes) {
        this.lotes = lotes;
        this.repasses = repasses;
        this.montagem = montagem;
        this.avisos = avisos;
        this.asaas = asaas;
        this.transacao = new TransactionTemplate(transacoes);
    }

    private record Pedido(String nome, String chave, ClienteAsaas.TipoChave tipo, BigDecimal valor, int parcelas,
                          java.time.LocalDate dataRef, String recusa, String motivoDono) {
    }

    public Resultado enviar(UUID loteId, AsaasAmbiente ambiente) {
        // --------------------------------------------------- 1. trava e 2. chave
        Pedido pedido = transacao.execute(s -> {
            RepasseLote l = lotes.travar(loteId).orElse(null);
            if (l == null) return new Pedido(null, null, null, null, 0, null, "Lote não encontrado.", null);
            if (l.getStatus() != LoteStatus.preparado && l.getStatus() != LoteStatus.falhou) {
                return new Pedido(null, null, null, l.getValor(), 0, null,
                        "Este lote não está disponível para envio (já foi enviado, está sendo enviado ou aguarda verificação).",
                        null);
            }
            if (l.getTentativas() > 0) l.setHistorico(comTentativaAnterior(l));
            l.setStatus(LoteStatus.enviando);
            l.setTentativas(l.getTentativas() + 1);
            l.setAsaasTransferenciaId(null);
            l.setErro(null);

            MontagemDeLotes.Chave k = montagem.chaveDo(l);
            String nome = k.nome() == null ? "beneficiário" : k.nome();
            l.setNomeBeneficiario(nome);
            l.setChavePix(k.chave());
            l.setChavePixTipo(k.tipo() == null ? null : k.tipo().name());
            int parcelas = repasses.doLote(loteId).size();
            if (k.chave() == null) {
                return new Pedido(nome, null, null, l.getValor(), parcelas, l.getDataRef(), null, "sem_chave");
            }
            ClienteAsaas.TipoChave tipo = ChavesPix.tipo(k.chave(), k.tipo());
            if (tipo == null) {
                return new Pedido(nome, k.chave(), null, l.getValor(), parcelas, l.getDataRef(), null, "formato");
            }
            return new Pedido(nome, k.chave(), tipo, l.getValor(), parcelas, l.getDataRef(), null, null);
        });

        if (pedido.recusa() != null) {
            return new Resultado(Situacao.indisponivel, pedido.nome(), pedido.valor(), pedido.recusa());
        }
        if ("sem_chave".equals(pedido.motivoDono())) {
            Resultado r = falhar(loteId, Situacao.falhou, pedido,
                    pedido.nome() + " não tem chave Pix cadastrada. Cadastre e tente de novo.");
            avisarDono(loteId, "sem_chave");
            return r;
        }
        if ("formato".equals(pedido.motivoDono())) {
            Resultado r = falhar(loteId, Situacao.falhou, pedido, "A chave Pix de " + pedido.nome() + " (\"" + pedido.chave()
                    + "\") está num formato que não reconheço. Corrija no cadastro.");
            avisarDono(loteId, "formato");
            return r;
        }

        // ------------------------------------------------------------ 3. pedido
        ClienteAsaas.Transferencia t;
        try {
            t = asaas.criarTransferencia(ambiente, new ClienteAsaas.DadosTransferencia(pedido.valor(), pedido.chave(),
                    pedido.tipo(), "Trilha · repasse " + String.format("%02d/%d", pedido.dataRef().getMonthValue(),
                    pedido.dataRef().getYear()) + " · " + Math.max(1, pedido.parcelas()) + " parcela(s)", loteId.toString()));
        } catch (AsaasException e) {
            if (e.recusaCerta()) {
                Resultado r = falhar(loteId, Situacao.falhou, pedido, e.getMessage());
                // Saldo, limite e afins são da Trilha: o dono não é incomodado.
                if (ChavesPix.ehProblemaDeChave(e.getMessage())) avisarDono(loteId, "recusada");
                return r;
            }
            LOG.error("Resposta incerta do Asaas no lote {}: {}", loteId, e.getMessage());
            return falhar(loteId, Situacao.verificar, pedido,
                    "Não tive resposta clara do Asaas. Confira no Asaas se esta transferência existe antes de tentar de novo.");
        }

        try {
            transacao.executeWithoutResult(s -> {
                OffsetDateTime agora = OffsetDateTime.now();
                RepasseLote l = lotes.findById(loteId).orElseThrow();
                l.setStatus(LoteStatus.enviado);
                l.setAsaasTransferenciaId(t.id());
                l.setAsaasStatus(t.status());
                l.setChavePixTipo(pedido.tipo().name());
                l.setEnviadoEm(agora);
                repasses.doLote(loteId).forEach(r -> {
                    r.setStatus(RepasseStatus.enviado);
                    r.setEnviadoEm(agora);
                    r.setChavePix(pedido.chave());
                    r.setChavePixTipo(pedido.tipo().name());
                    r.setErro(null);
                });
            });
        } catch (RuntimeException e) {
            // A transferência EXISTE no Asaas e não ficou registrada aqui: o lote fica "enviando".
            LOG.error("Transferência {} criada no Asaas mas não registrada (lote {})", t.id(), loteId, e);
            return new Resultado(Situacao.verificar, pedido.nome(), pedido.valor(),
                    "Transferência " + t.id() + " criada no Asaas, mas não registrada aqui. Avise o suporte.");
        }
        return new Resultado(Situacao.enviado, pedido.nome(), pedido.valor(), null);
    }

    // ------------------------------------------------------------------ apoio

    private Resultado falhar(UUID loteId, Situacao situacao, Pedido pedido, String erro) {
        transacao.executeWithoutResult(s -> {
            RepasseLote l = lotes.findById(loteId).orElseThrow();
            l.setStatus(situacao == Situacao.verificar ? LoteStatus.verificar : LoteStatus.falhou);
            l.setErro(erro);
            repasses.doLote(loteId).forEach(r -> {
                r.setStatus(RepasseStatus.falhou);
                r.setErro(situacao == Situacao.verificar ? "verificar no Asaas" : "ver o lote");
            });
        });
        return new Resultado(situacao, pedido.nome(), pedido.valor(), erro);
    }

    /** A tentativa anterior entra no histórico: a coluna da chave é reescrita a cada envio. */
    private static String comTentativaAnterior(RepasseLote l) {
        List<Object> historico = new ArrayList<>();
        try {
            Object lido = JSON.readValue(l.getHistorico() == null ? "[]" : l.getHistorico(), List.class);
            if (lido instanceof List<?> lista) historico.addAll(lista);
        } catch (RuntimeException ignorada) {
            // histórico ilegível: começa de novo, sem perder a tentativa atual
        }
        Map<String, Object> anterior = new LinkedHashMap<>();
        anterior.put("tentativa", l.getTentativas());
        anterior.put("transferencia", l.getAsaasTransferenciaId());
        anterior.put("erro", l.getErro());
        anterior.put("chave", l.getChavePix());
        anterior.put("em", OffsetDateTime.now().toString());
        historico.add(anterior);
        return JSON.writeValueAsString(historico);
    }

    /** O aviso no sino do dono da chave (avisarDonoDoRepasse do painel). Um por lote. */
    private void avisarDono(UUID loteId, String motivo) {
        try {
            transacao.executeWithoutResult(s -> {
                String chaveAviso = "pix-recusada-dono:" + loteId;
                if (avisos.existsByChave(chaveAviso)) return;
                RepasseLote l = lotes.findById(loteId).orElseThrow();
                String valor = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(l.getValor());
                Aviso a = new Aviso();
                a.setChave(chaveAviso);
                a.setTipo("repasse");
                a.setGravidade(AvisoGravidade.problema);
                a.setTitulo("Repasse de " + valor + " não enviado: confira sua chave Pix");
                a.setTexto("sem_chave".equals(motivo)
                        ? "Não há chave Pix cadastrada. Cadastre e fale com a equipe da Trilha para enviarmos de novo."
                        : "A chave cadastrada (" + Optional.ofNullable(ChavesPix.mascarar(montagem.chaveDo(l).chave())).orElse("—")
                        + ") não funcionou. Corrija e fale com a equipe da Trilha para enviarmos de novo.");
                if (l.getBeneficiario() == RepasseBeneficiario.corretor) {
                    a.setParceiro(l.getParceiro());
                } else {
                    a.setIncorporadora(l.getIncorporadora());
                    // Sem acesso ao painel, não há tela para onde mandar.
                    if (l.getIncorporadora().getConta() != null) a.setLink("/perfil");
                }
                avisos.save(a);
            });
        } catch (RuntimeException e) {
            LOG.error("Aviso ao dono da chave do lote {} não gravado", loteId, e);
        }
    }
}
