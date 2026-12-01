package online.trilha.api.conta;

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
@RequestMapping("/api/v1/contas")
@SecurityRequirement(name = "bearer-key")
public class ContaController {

    private final ContaConsultaService contas;
    private final RecorteService recortes;

    public ContaController(ContaConsultaService contas, RecorteService recortes) {
        this.contas = contas;
        this.recortes = recortes;
    }

    @GetMapping
    public List<ContaDto> listar(@AuthenticationPrincipal UsuarioLogado usuario) {
        return contas.listar(recortes.de(usuario));
    }

    @GetMapping("/{id}")
    public ContaDto buscar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return contas.buscar(recortes.de(usuario), id);
    }
}
