package online.trilha.api.rotina;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import online.trilha.api.configfinanceiro.AsaasAmbiente;
import online.trilha.api.configfinanceiro.ConfigFinanceiroRepository;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.infra.security.UsuarioLogado;
import online.trilha.api.parcela.Vencimentos;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * Rodar uma rotina à mão. Só a Trilha.
 *
 * `?data=AAAA-MM-DD` finge que hoje é outro dia, para TESTAR o dia de geração
 * sem esperar o mês virar — só com o Asaas em modo de teste (sandbox), como no
 * painel. Na conta real, a data é sempre a de hoje.
 */
@RestController
@RequestMapping("/api/v1/rotinas")
@SecurityRequirement(name = "bearer-key")
public class RotinaController {

    private final RotinaCobrancaService cobranca;
    private final ConfigFinanceiroRepository config;
    private final RecorteService recortes;

    public RotinaController(RotinaCobrancaService cobranca, ConfigFinanceiroRepository config, RecorteService recortes) {
        this.cobranca = cobranca;
        this.config = config;
        this.recortes = recortes;
    }

    @PostMapping("/cobranca")
    public RotinaCobrancaService.Resumo cobranca(@AuthenticationPrincipal UsuarioLogado usuario,
                                                 @RequestParam(required = false)
                                                 @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        RecorteDeAcesso r = recortes.de(usuario);
        if (!r.admin()) throw new SemPermissaoException("Só a Trilha roda as rotinas.");
        LocalDate hoje = LocalDate.now(Vencimentos.BRASILIA);
        if (data != null && !data.equals(hoje)) {
            boolean sandbox = config.findById(true).map(c -> c.getAsaasAmbiente() == AsaasAmbiente.sandbox).orElse(false);
            if (!sandbox) throw new RegraDeNegocioException("Simular data só é permitido com o Asaas em modo de teste.");
            hoje = data;
        }
        return cobranca.rodar(hoje);
    }
}
