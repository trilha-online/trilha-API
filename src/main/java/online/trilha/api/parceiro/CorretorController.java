package online.trilha.api.parceiro;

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

/** Na API o "parceiro" do banco aparece como corretor, que é como todo mundo chama. */
@RestController
@RequestMapping("/api/v1/corretores")
@SecurityRequirement(name = "bearer-key")
public class CorretorController {

    private final CorretorService corretores;
    private final RecorteService recortes;

    public CorretorController(CorretorService corretores, RecorteService recortes) {
        this.corretores = corretores;
        this.recortes = recortes;
    }

    @GetMapping
    public List<CorretorDto> listar(@AuthenticationPrincipal UsuarioLogado usuario) {
        return corretores.listar(recortes.de(usuario));
    }

    @GetMapping("/{id}")
    public CorretorDto buscar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return corretores.buscar(recortes.de(usuario), id);
    }
}
