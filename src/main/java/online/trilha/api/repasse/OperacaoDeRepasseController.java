package online.trilha.api.repasse;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import online.trilha.api.configfinanceiro.ConfigFinanceiro;
import online.trilha.api.configfinanceiro.ConfigFinanceiroRepository;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.infra.security.UsuarioLogado;
import online.trilha.api.parcela.Vencimentos;
import online.trilha.api.rotina.RotinaRepasseService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Os botões da tela de Repasses (app/actions/repasses.ts do painel). Todos só
 * da Trilha.
 *
 *   POST /lotes/{id}/enviar   — lote que falhou (chave corrigida, saldo
 *                               reposto…): tentar de novo agora.
 *   POST /lotes/{id}/nao-saiu — lote em "verificar": alguém conferiu no Asaas e
 *                               a transferência NÃO existe. Volta para "falhou",
 *                               e aí o "enviar" é permitido. Quem confirma assume
 *                               a conferência — por isso é um passo separado.
 *   POST /gerar-agora         — monta e envia os repasses prontos agora, fora
 *                               da janela.
 */
@RestController
@RequestMapping("/api/v1/repasses")
@SecurityRequirement(name = "bearer-key")
public class OperacaoDeRepasseController {

    private static final DateTimeFormatter QUANDO = DateTimeFormatter.ofPattern("dd/MM/yyyy, HH:mm:ss");

    private final EnvioDeLote envio;
    private final RotinaRepasseService rotina;
    private final RepasseLoteRepository lotes;
    private final ConfigFinanceiroRepository config;
    private final TransactionTemplate transacao;

    public OperacaoDeRepasseController(EnvioDeLote envio, RotinaRepasseService rotina, RepasseLoteRepository lotes,
                          ConfigFinanceiroRepository config, PlatformTransactionManager transacoes) {
        this.envio = envio;
        this.rotina = rotina;
        this.lotes = lotes;
        this.config = config;
        this.transacao = new TransactionTemplate(transacoes);
    }

    /** Responde 200 também quando o Asaas recusa: o lote mudou de estado, e o erro vem no corpo. */
    @PostMapping("/lotes/{id}/enviar")
    public EnvioDeLote.Resultado enviar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        ConfigFinanceiro cfg = exigirAdminERepasseLigado(usuario);
        EnvioDeLote.Resultado r = envio.enviar(id, cfg.getAsaasAmbiente());
        if (r.situacao() == EnvioDeLote.Situacao.indisponivel) throw new RegraDeNegocioException(r.erro());
        return r;
    }

    @PostMapping("/lotes/{id}/nao-saiu")
    public void naoSaiu(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        if (!usuario.ehAdminTrilha()) throw new SemPermissaoException("Só a Trilha opera repasses.");
        String quando = ZonedDateTime.now(Vencimentos.BRASILIA).format(QUANDO);
        transacao.executeWithoutResult(s -> {
            RepasseLote l = lotes.travar(id).orElse(null);
            if (l == null || (l.getStatus() != LoteStatus.verificar && l.getStatus() != LoteStatus.enviando)) {
                throw new RegraDeNegocioException("Este lote não está aguardando verificação.");
            }
            l.setStatus(LoteStatus.falhou);
            l.setErro("Conferido no Asaas por " + usuario.nome() + " em " + quando + ": a transferência não existe.");
        });
    }

    @PostMapping("/gerar-agora")
    public RotinaRepasseService.Resumo gerarAgora(@AuthenticationPrincipal UsuarioLogado usuario) {
        exigirAdminERepasseLigado(usuario);
        return rotina.rodar(LocalDate.now(Vencimentos.BRASILIA), true);
    }

    private ConfigFinanceiro exigirAdminERepasseLigado(UsuarioLogado usuario) {
        if (!usuario.ehAdminTrilha()) throw new SemPermissaoException("Só a Trilha opera repasses.");
        ConfigFinanceiro cfg = config.findById(true).orElse(null);
        if (cfg == null || !cfg.isRepasseLigado()) {
            throw new RegraDeNegocioException("Os repasses estão desligados na configuração do financeiro.");
        }
        return cfg;
    }
}
