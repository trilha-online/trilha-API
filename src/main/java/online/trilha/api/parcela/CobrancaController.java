package online.trilha.api.parcela;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** A cobrança no Asaas. Só a Trilha. */
@RestController
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearer-key")
public class CobrancaController {

    private final CobrancaService cobrancas;
    private final RecorteService recortes;

    public CobrancaController(CobrancaService cobrancas, RecorteService recortes) {
        this.cobrancas = cobrancas;
        this.recortes = recortes;
    }

    public record Liberacao(@NotNull(message = "Informe se a cobrança fica ligada.") Boolean ligar) {
    }

    /** Gera a cobrança Pix da parcela (ou devolve a que já existe). */
    @PostMapping("/parcelas/{id}/cobranca")
    public CobrancaService.Gerada cobrar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return cobrancas.cobrarPelaTrilha(recortes.de(usuario), id);
    }

    /** Libera (ou bloqueia) o negócio para cobrança na conta real do Asaas. */
    @PutMapping("/negocios/{id}/cobranca-automatica")
    public ResponseEntity<Void> liberar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                        @RequestBody @Valid Liberacao dados) {
        cobrancas.cobrancaAutomatica(recortes.de(usuario), id, dados.ligar());
        return ResponseEntity.noContent().build();
    }
}
