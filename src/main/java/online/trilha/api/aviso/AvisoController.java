package online.trilha.api.aviso;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/avisos")
@SecurityRequirement(name = "bearer-key")
public class AvisoController {

    private final AvisoService avisos;
    private final RecorteService recortes;

    public AvisoController(AvisoService avisos, RecorteService recortes) {
        this.avisos = avisos;
        this.recortes = recortes;
    }

    @GetMapping
    public SinoDto sino(@AuthenticationPrincipal UsuarioLogado usuario) {
        return avisos.sino(recortes.de(usuario));
    }

    @PostMapping("/lidos")
    public ResponseEntity<Void> marcarLidos(@AuthenticationPrincipal UsuarioLogado usuario,
                                            @RequestBody(required = false) MarcarLidosDto dados) {
        avisos.marcarLidos(recortes.de(usuario), dados == null ? null : dados.ids());
        return ResponseEntity.noContent().build();
    }
}
