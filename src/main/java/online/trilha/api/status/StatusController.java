package online.trilha.api.status;

import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** Rota pública para conferir se a API está no ar e qual perfil ela carregou. */
@RestController
@RequestMapping("/api/v1/status")
public class StatusController {

    private final Environment ambiente;

    public StatusController(Environment ambiente) {
        this.ambiente = ambiente;
    }

    @GetMapping
    public StatusDto status() {
        // Lê o perfil que de fato está ativo, e não o texto da propriedade:
        // assim os testes e o ambiente online mostram a verdade.
        String perfil = String.join(",", ambiente.getActiveProfiles());
        return new StatusDto("no ar", perfil, Instant.now().toString());
    }

    public record StatusDto(String situacao, String perfil, String momento) {
    }
}
