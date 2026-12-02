package online.trilha.api.ficha;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Salvar as fichas. A leitura fica no NegocioController (GET nas mesmas rotas). */
@RestController
@RequestMapping("/api/v1/negocios/{negocioId}")
@SecurityRequirement(name = "bearer-key")
public class FichaController {

    private final FichaEscritaService escrita;
    private final RecorteService recortes;

    public FichaController(FichaEscritaService escrita, RecorteService recortes) {
        this.escrita = escrita;
        this.recortes = recortes;
    }

    @PutMapping("/ficha-comprador")
    public FichaCompradorDto salvarComprador(@AuthenticationPrincipal UsuarioLogado usuario,
                                             @PathVariable UUID negocioId,
                                             @RequestBody @Valid FichaFormularios.FichaComprador dados) {
        // Devolve o que foi gravado: se esta ficha fechou o checklist, o corretor
        // já não leria a ficha (na trilha), mas acabou de salvá-la.
        return escrita.salvarComprador(recortes.de(usuario), negocioId, dados);
    }

    @PutMapping("/ficha-vendedor")
    public FichaVendedorDto salvarVendedor(@AuthenticationPrincipal UsuarioLogado usuario,
                                           @PathVariable UUID negocioId,
                                           @RequestBody @Valid FichaFormularios.FichaVendedor dados) {
        return escrita.salvarVendedor(recortes.de(usuario), negocioId, dados);
    }
}
