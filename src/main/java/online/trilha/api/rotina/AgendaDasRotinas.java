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

    public AgendaDasRotinas(RotinaCobrancaService cobranca) {
        this.cobranca = cobranca;
    }

    @Scheduled(cron = "${api.rotinas.cobranca.cron:-}", zone = "America/Sao_Paulo")
    public void cobrancaDoDia() {
        try {
            var resumo = cobranca.rodar(LocalDate.now(Vencimentos.BRASILIA));
            LOG.info("Rotina de cobrança: {} de {} geradas, {} falhas, {} vencidas sem cobrança",
                    resumo.geradas(), resumo.candidatas(), resumo.falhas().size(), resumo.vencidasSemCobranca().size());
        } catch (RuntimeException e) {
            // Sprint 7: o vigia do financeiro avisa quando a rotina não terminou.
            LOG.error("Rotina de cobrança caiu no meio", e);
        }
    }
}
