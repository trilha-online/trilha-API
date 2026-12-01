package online.trilha.api.repasse;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Os lotes de repasse: o Pix que sai para cada pessoa. Os repasses de um negócio ficam em /negocios/{id}/repasses. */
@RestController
@RequestMapping("/api/v1/repasses/lotes")
@SecurityRequirement(name = "bearer-key")
public class LoteController {

    private final LoteService lotes;
    private final RecorteService recortes;

    public LoteController(LoteService lotes, RecorteService recortes) {
        this.lotes = lotes;
        this.recortes = recortes;
    }

    @GetMapping
    public List<LoteDto> lotes(@AuthenticationPrincipal UsuarioLogado usuario) {
        return lotes.listar(recortes.de(usuario));
    }

    @GetMapping("/{id}")
    public LoteDto lote(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return lotes.buscar(recortes.de(usuario), id);
    }
}
