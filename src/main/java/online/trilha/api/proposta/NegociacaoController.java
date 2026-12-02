package online.trilha.api.proposta;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** A negociação aberta pela Trilha: proposta que já nasce aceita, com o negócio aberto. */
@RestController
@RequestMapping("/api/v1/negociacoes")
@SecurityRequirement(name = "bearer-key")
public class NegociacaoController {

    private final NegociacaoService negociacoes;
    private final RecorteService recortes;

    public NegociacaoController(NegociacaoService negociacoes, RecorteService recortes) {
        this.negociacoes = negociacoes;
        this.recortes = recortes;
    }

    @PostMapping
    public ResponseEntity<NegociacaoService.Aberta> abrir(@AuthenticationPrincipal UsuarioLogado usuario,
                                                          @RequestBody @Valid NegociacaoDto dados) {
        return ResponseEntity.status(201).body(negociacoes.abrir(recortes.de(usuario), dados));
    }
}
