package online.trilha.api.rotina;

import online.trilha.api.aviso.Aviso;
import online.trilha.api.aviso.AvisoGravidade;
import online.trilha.api.aviso.AvisoRepository;
import online.trilha.api.configfinanceiro.ConfigFinanceiro;
import online.trilha.api.configfinanceiro.ConfigFinanceiroRepository;
import online.trilha.api.infra.asaas.AsaasException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.parcela.CobrancaService;
import online.trilha.api.parcela.Parcela;
import online.trilha.api.parcela.ParcelaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A rotina diária de cobrança — o lib/rotina-cobranca.ts do painel:
 *   1. interruptor geral desligado → registra e para;
 *   2. a lista do que cobrar hoje (ParcelaRepository.paraCobrar);
 *   3. cobra uma por uma pela MESMA regra do botão (CobrancaService.cobrar) —
 *      as travas são as mesmas, e cobrança repetida é impossível;
 *   4. lista as parcelas vencidas sem cobrança (viram alerta, não cobrança);
 *   5. grava o resumo em rotina_execucao;
 *   6. se algo precisa de gente, avisa no sino da Trilha.
 *
 * Diferenças do painel: não há o limite de 35 s da Vercel (a API roda no
 * próprio servidor), então nada fica "para amanhã"; e o WhatsApp de alerta
 * entra no Sprint 7 — por ora o aviso vai só para o sino.
 */
@Service
public class RotinaCobrancaService {

    private static final Logger LOG = LoggerFactory.getLogger(RotinaCobrancaService.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ConfigFinanceiroRepository config;
    private final ParcelaRepository parcelas;
    private final CobrancaService cobrancas;
    private final RotinaExecucaoRepository execucoes;
    private final AvisoRepository avisos;
    private final TransactionTemplate transacao;

    public RotinaCobrancaService(ConfigFinanceiroRepository config, ParcelaRepository parcelas,
                                 CobrancaService cobrancas, RotinaExecucaoRepository execucoes, AvisoRepository avisos,
                                 PlatformTransactionManager transacoes) {
        this.config = config;
        this.parcelas = parcelas;
        this.cobrancas = cobrancas;
        this.execucoes = execucoes;
        this.avisos = avisos;
        this.transacao = new TransactionTemplate(transacoes);
    }

    public record Falha(UUID parcelaId, int numero, String erro) {
    }

    public record Vencida(String unidade, int numero, LocalDate vencimento) {
    }

    public record Resumo(LocalDate data, boolean ligada, int candidatas, int geradas, List<Falha> falhas,
                         List<Vencida> vencidasSemCobranca) {
    }

    public Resumo rodar(LocalDate hoje) {
        UUID execucao = transacao.execute(s -> {
            RotinaExecucao e = new RotinaExecucao();
            e.setRotina(Rotina.cobranca);
            e.setDataRef(hoje);
            return execucoes.save(e).getId();
        });

        ConfigFinanceiro cfg = transacao.execute(s -> config.findById(true).orElse(null));
        if (cfg == null) return terminar(execucao, new Resumo(hoje, false, 0, 0, List.of(), List.of()),
                "config_financeiro não encontrada");
        if (!cfg.isCobrancaLigada()) return terminar(execucao, new Resumo(hoje, false, 0, 0, List.of(), List.of()), null);

        List<UUID> candidatas = transacao.execute(s -> parcelas.paraCobrar(hoje));
        int geradas = 0;
        List<Falha> falhas = new ArrayList<>();
        for (UUID id : candidatas) {
            try {
                cobrancas.cobrar(id);
                geradas++;
            } catch (RegraDeNegocioException | AsaasException e) {
                falhas.add(new Falha(id, numeroDa(id), e.getMessage()));
            } catch (RuntimeException e) {
                LOG.error("Rotina de cobrança: falha inesperada na parcela {}", id, e);
                falhas.add(new Falha(id, numeroDa(id), "Erro inesperado: " + e.getMessage()));
            }
        }

        List<Vencida> vencidas = transacao.execute(s -> parcelas.vencidasSemCobranca(hoje).stream()
                .map(id -> parcelas.findById(id).orElseThrow())
                .map(p -> new Vencida(p.getNegocio().getImovel().getIdentificacao(), p.getNumero(), p.getVencimento()))
                .toList());

        Resumo resumo = new Resumo(hoje, true, candidatas.size(), geradas, falhas, vencidas);
        if (!falhas.isEmpty() || !vencidas.isEmpty()) avisar(resumo);
        return terminar(execucao, resumo, null);
    }

    // ------------------------------------------------------------------ apoio

    private int numeroDa(UUID parcelaId) {
        Integer n = transacao.execute(s -> parcelas.findById(parcelaId).map(Parcela::getNumero).orElse(-1));
        return n == null ? -1 : n;
    }

    /** O aviso no sino da Trilha, com o mesmo texto que o painel manda (até 10 de cada). */
    private void avisar(Resumo r) {
        List<String> linhas = new ArrayList<>();
        linhas.add("Geradas: " + r.geradas() + " de " + r.candidatas() + ".");
        if (!r.falhas().isEmpty()) {
            linhas.add("");
            linhas.add(r.falhas().size() + " falharam:");
            r.falhas().stream().limit(10).forEach(f -> linhas.add("• " + rotulo(f.numero()) + ": " + f.erro()));
        }
        if (!r.vencidasSemCobranca().isEmpty()) {
            linhas.add("");
            linhas.add(r.vencidasSemCobranca().size() + " venceram sem cobrança:");
            r.vencidasSemCobranca().stream().limit(10).forEach(v -> linhas.add(
                    "• " + v.unidade() + ", " + rotulo(v.numero()) + ", venceu " + v.vencimento().format(BR)));
        }
        linhas.add("");
        linhas.add("Confira no painel, na tela da trilha.");

        transacao.executeWithoutResult(s -> {
            Aviso a = new Aviso();
            a.setTipo("cobranca");
            a.setGravidade(AvisoGravidade.problema);
            a.setTitulo("Rotina de cobrança de " + r.data().format(BR) + ": precisa de atenção");
            a.setTexto(String.join("\n", linhas).trim());
            a.setLink("/trilhas");
            avisos.save(a);
        });
    }

    private Resumo terminar(UUID execucao, Resumo resumo, String erro) {
        transacao.executeWithoutResult(s -> execucoes.findById(execucao).ifPresent(e -> {
            e.setTerminouEm(OffsetDateTime.now());
            e.setResumo(JSON.writeValueAsString(resumo));
            e.setErro(erro);
        }));
        return resumo;
    }

    private static String rotulo(int numero) {
        return numero == 0 ? "ato" : "parcela " + numero;
    }
}
