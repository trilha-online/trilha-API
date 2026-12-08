package online.trilha.api.parcela;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Pagamento manual das parcelas. Só a Trilha. Devolvem as parcelas do negócio, atualizadas. */
@RestController
@RequestMapping("/api/v1/parcelas/{id}")
@SecurityRequirement(name = "bearer-key")
public class PagamentoController {

    private final PagamentoService pagamentos;
    private final ParcelaService parcelas;
    private final RecorteService recortes;

    public PagamentoController(PagamentoService pagamentos, ParcelaService parcelas, RecorteService recortes) {
        this.pagamentos = pagamentos;
        this.parcelas = parcelas;
        this.recortes = recortes;
    }

    @PostMapping("/pagar")
    public List<ParcelaDto> pagar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        RecorteDeAcesso r = recortes.de(usuario);
        return parcelas.doNegocio(r, pagamentos.marcarPaga(r, id));
    }

    @PostMapping("/desfazer-pagamento")
    public List<ParcelaDto> desfazer(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        RecorteDeAcesso r = recortes.de(usuario);
        return parcelas.doNegocio(r, pagamentos.desfazer(r, id));
    }

    @PostMapping("/pagar-no-sistema-antigo")
    public List<ParcelaDto> pagarNoSistemaAntigo(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        RecorteDeAcesso r = recortes.de(usuario);
        return parcelas.doNegocio(r, pagamentos.pagarNoSistemaAntigo(r, id));
    }
}
