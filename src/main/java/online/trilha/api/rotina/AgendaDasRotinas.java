package online.trilha.api.rotina;

import online.trilha.api.parcela.Vencimentos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.LocalDate;

/**
 * Quem dispara as rotinas automáticas. No painel era a Vercel chamando uma rota
 * com um segredo; aqui é o próprio servidor. O horário vem da configuração:
 * "-" desliga (dev e testes automáticos); nos perfis teste e producao, 6h de
 * Brasília.
 */
@Configuration
@EnableScheduling
public class AgendaDasRotinas {

    private static final Logger LOG = LoggerFactory.getLogger(AgendaDasRotinas.class);

    private final RotinaCobrancaService cobranca;
    private final RotinaRepasseService repasse;

    public AgendaDasRotinas(RotinaCobrancaService cobranca, RotinaRepasseService repasse) {
        this.cobranca = cobranca;
        this.repasse = repasse;
    }

    /** Como no painel: primeiro a cobrança, depois o repasse (que só age nos dias da janela). */
    @Scheduled(cron = "${api.rotinas.cobranca.cron:-}", zone = "America/Sao_Paulo")
    public void financeiroDoDia() {
        LocalDate hoje = LocalDate.now(Vencimentos.BRASILIA);
        try {
            var resumo = cobranca.rodar(hoje);
            LOG.info("Rotina de cobrança: {} de {} geradas, {} falhas, {} vencidas sem cobrança",
                    resumo.geradas(), resumo.candidatas(), resumo.falhas().size(), resumo.vencidasSemCobranca().size());
        } catch (RuntimeException e) {
            // Sprint 7: o vigia do financeiro avisa quando a rotina não terminou.
            LOG.error("Rotina de cobrança caiu no meio", e);
        }
        try {
            var resumo = repasse.rodar(hoje, false);
            if (resumo.executou()) {
                LOG.info("Rotina de repasse: {} lotes montados, {} Pix enviados, {} problemas, {} presos",
                        resumo.lotesMontados(), resumo.enviados().size(), resumo.problemas().size(),
                        resumo.presosParaVerificar());
            }
        } catch (RuntimeException e) {
            LOG.error("Rotina de repasse caiu no meio", e);
        }
    }
}
