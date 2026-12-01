package online.trilha.api.proposta;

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

@RestController
@RequestMapping("/api/v1/propostas")
@SecurityRequirement(name = "bearer-key")
public class PropostaController {

    private final PropostaService propostas;
    private final RecorteService recortes;

    public PropostaController(PropostaService propostas, RecorteService recortes) {
        this.propostas = propostas;
        this.recortes = recortes;
    }

    @GetMapping
    public List<PropostaDto> listar(@AuthenticationPrincipal UsuarioLogado usuario) {
        return propostas.listar(recortes.de(usuario));
    }

    @GetMapping("/{id}")
    public PropostaDto buscar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return propostas.buscar(recortes.de(usuario), id);
    }
}
