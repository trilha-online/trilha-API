package online.trilha.api.rotina;

import online.trilha.api.aviso.Aviso;
import online.trilha.api.aviso.AvisoGravidade;
import online.trilha.api.aviso.AvisoRepository;
import online.trilha.api.configfinanceiro.ConfigFinanceiro;
import online.trilha.api.configfinanceiro.ConfigFinanceiroRepository;
import online.trilha.api.repasse.EnvioDeLote;
import online.trilha.api.repasse.LoteStatus;
import online.trilha.api.repasse.MontagemDeLotes;
import online.trilha.api.repasse.RepasseLoteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * A rotina de repasse — o lib/rotina-repasse.ts do painel. Roda junto da de
 * cobrança, às 6h, mas só faz algo nos dias da janela (config_financeiro,
 * hoje 13 e 14) — a não ser que a Trilha peça "gerar repasses agora" (forcar).
 *
 *   1. interruptor repasse_ligado desligado → para;
 *   2. lote preso em "enviando" há mais de 15 min (queda no meio) → "verificar";
 *   3. monta os lotes: um por pessoa, com a soma dos repasses prontos;
 *   4. envia os lotes preparados (inclusive sobras de ontem), um a um, pela
 *      MESMA regra do botão (EnvioDeLote);
 *   5. registra em rotina_execucao e avisa no sino da Trilha: quanto ficou
 *      esperando aprovação no Asaas e o que deu problema.
 *
 * Diferenças do painel: sem o limite de 40 s da Vercel (nada fica para a
 * próxima execução por tempo); o WhatsApp de alerta entra no Sprint 7.
 */
@Service
public class RotinaRepasseService {

    private static final Logger LOG = LoggerFactory.getLogger(RotinaRepasseService.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final String PRESO = "O envio foi interrompido no meio. Confira no Asaas se a transferência existe.";

    private final ConfigFinanceiroRepository config;
    private final RepasseLoteRepository lotes;
    private final MontagemDeLotes montagem;
    private final EnvioDeLote envio;
    private final RotinaExecucaoRepository execucoes;
    private final AvisoRepository avisos;
    private final TransactionTemplate transacao;

    public RotinaRepasseService(ConfigFinanceiroRepository config, RepasseLoteRepository lotes, MontagemDeLotes montagem,
                                EnvioDeLote envio, RotinaExecucaoRepository execucoes, AvisoRepository avisos,
                                PlatformTransactionManager transacoes) {
        this.config = config;
        this.lotes = lotes;
        this.montagem = montagem;
        this.envio = envio;
        this.execucoes = execucoes;
        this.avisos = avisos;
        this.transacao = new TransactionTemplate(transacoes);
    }

    public record Enviado(String nome, BigDecimal valor) {
    }

    public record Problema(String nome, String erro, String situacao) {
    }

    public record Resumo(LocalDate data, boolean executou, String motivo, int lotesMontados, List<Enviado> enviados,
                         List<Problema> problemas, int presosParaVerificar) {

        static Resumo naoExecutou(LocalDate data, String motivo) {
            return new Resumo(data, false, motivo, 0, List.of(), List.of(), 0);
        }
    }

    public Resumo rodar(LocalDate hoje, boolean forcar) {
        ConfigFinanceiro cfg = transacao.execute(s -> config.findById(true).orElse(null));
        if (cfg == null) return Resumo.naoExecutou(hoje, "config_financeiro não encontrada");
        if (!cfg.isRepasseLigado()) return Resumo.naoExecutou(hoje, "repasse desligado");
        int dia = hoje.getDayOfMonth();
        if (!forcar && (dia < cfg.getDiaRepasseInicio() || dia > cfg.getDiaRepasseFim())) {
            return Resumo.naoExecutou(hoje, "fora da janela de repasse");
        }

        UUID execucao = transacao.execute(s -> {
            RotinaExecucao e = new RotinaExecucao();
            e.setRotina(Rotina.repasse);
            e.setDataRef(hoje);
            return execucoes.save(e).getId();
        });

        // ------------------------------------------- 2. presos no meio do envio
        Integer presos = transacao.execute(s -> {
            var lista = lotes.presosEnviando(OffsetDateTime.now().minusMinutes(15));
            lista.forEach(l -> {
                l.setStatus(LoteStatus.verificar);
                l.setErro(PRESO);
            });
            return lista.size();
        });

        // ------------------------------------------------------ 3. montar lotes
        int montados;
        try {
            montados = montagem.montar(hoje);
        } catch (RuntimeException e) {
            LOG.error("Rotina de repasse: falha ao montar os lotes", e);
            Resumo r = new Resumo(hoje, true, null, 0, List.of(), List.of(), presos);
            terminar(execucao, r, "montar lotes: " + e.getMessage());
            return r;
        }

        // ------------------------------------------------------------ 4. enviar
        List<Enviado> enviados = new ArrayList<>();
        List<Problema> problemas = new ArrayList<>();
        for (UUID id : Objects.requireNonNull(transacao.execute(s -> lotes.preparados()))) {
            EnvioDeLote.Resultado r;
            try {
                r = envio.enviar(id, cfg.getAsaasAmbiente());
            } catch (RuntimeException e) {
                LOG.error("Rotina de repasse: falha inesperada no lote {}", id, e);
                problemas.add(new Problema("lote", "Erro inesperado: " + e.getMessage(), "falhou"));
                continue;
            }
            if (r.ok()) enviados.add(new Enviado(r.nome(), r.valor()));
            else if (r.situacao() != EnvioDeLote.Situacao.indisponivel) {
                problemas.add(new Problema(r.nome() == null ? "lote" : r.nome(), r.erro(), r.situacao().name()));
            }
        }

        Resumo resumo = new Resumo(hoje, true, null, montados, enviados, problemas, presos);
        if (!enviados.isEmpty() || !problemas.isEmpty() || presos > 0) avisar(resumo);
        terminar(execucao, resumo, null);
        return resumo;
    }

    // ------------------------------------------------------------------ apoio

    /** O aviso no sino da Trilha, com o texto que o painel manda (até 15 enviados e 10 problemas). */
    private void avisar(Resumo r) {
        NumberFormat brl = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));
        BigDecimal total = r.enviados().stream().map(Enviado::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<String> linhas = new ArrayList<>();
        if (!r.enviados().isEmpty()) {
            linhas.add("");
            linhas.add("*" + r.enviados().size() + " Pix aguardando SUA APROVAÇÃO no Asaas* (" + brl.format(total) + "):");
            r.enviados().stream().limit(15).forEach(e -> linhas.add("• " + e.nome() + ": " + brl.format(e.valor())));
        }
        if (!r.problemas().isEmpty()) {
            linhas.add("");
            linhas.add("*" + r.problemas().size() + " com problema:*");
            r.problemas().stream().limit(10).forEach(p -> linhas.add("• " + p.nome() + ": " + p.erro()));
        }
        if (r.presosParaVerificar() > 0) {
            linhas.add("");
            linhas.add("*" + r.presosParaVerificar() + " envio(s) interrompido(s)*: conferir no Asaas antes de reenviar.");
        }
        linhas.add("");
        linhas.add("Detalhes no painel, em Repasses.");

        boolean problema = !r.problemas().isEmpty() || r.presosParaVerificar() > 0;
        String data = r.data().format(BR);
        transacao.executeWithoutResult(s -> {
            Aviso a = new Aviso();
            a.setTipo("repasse");
            a.setGravidade(problema ? AvisoGravidade.problema : AvisoGravidade.atencao);
            a.setTitulo(problema ? "Repasses de " + data + ": há problema"
                    : "Repasses de " + data + ": " + r.enviados().size() + " Pix aguardando aprovação no Asaas");
            a.setTexto(String.join("\n", linhas).trim());
            a.setLink(problema ? "/repasses?aba=problema" : "/repasses?aba=aguardando");
            avisos.save(a);
        });
    }

    private void terminar(UUID execucao, Resumo resumo, String erro) {
        transacao.executeWithoutResult(s -> execucoes.findById(execucao).ifPresent(e -> {
            e.setTerminouEm(OffsetDateTime.now());
            e.setResumo(JSON.writeValueAsString(resumo));
            e.setErro(erro);
        }));
    }
}
