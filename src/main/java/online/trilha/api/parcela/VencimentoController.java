package online.trilha.api.parcela;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** As datas das parcelas de um negócio. Devolvem as parcelas já com as datas novas. */
@RestController
@RequestMapping("/api/v1/negocios/{negocioId}")
@SecurityRequirement(name = "bearer-key")
public class VencimentoController {

    private final VencimentoService vencimentos;
    private final ParcelaService parcelas;
    private final RecorteService recortes;

    public VencimentoController(VencimentoService vencimentos, ParcelaService parcelas, RecorteService recortes) {
        this.vencimentos = vencimentos;
        this.parcelas = parcelas;
        this.recortes = recortes;
    }

    public record Data(@NotNull(message = "Informe a data.") LocalDate data) {
    }

    @PutMapping("/primeiro-vencimento")
    public List<ParcelaDto> primeiro(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID negocioId,
                                     @RequestBody @Valid Data dados) {
        RecorteDeAcesso r = recortes.de(usuario);
        vencimentos.primeiroVencimento(r, negocioId, dados.data());
        return parcelas.doNegocio(r, negocioId);
    }

    @PutMapping("/vencimento-ato")
    public List<ParcelaDto> ato(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID negocioId,
                                @RequestBody @Valid Data dados) {
        RecorteDeAcesso r = recortes.de(usuario);
        vencimentos.vencimentoDoAto(r, negocioId, dados.data());
        return parcelas.doNegocio(r, negocioId);
    }
}
