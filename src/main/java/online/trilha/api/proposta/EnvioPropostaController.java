package online.trilha.api.proposta;

import jakarta.validation.Valid;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Envio de proposta pelo simulador. Público, como o painel: o corretor logado
 * manda o token e é reconhecido; o sem login se identifica no corpo.
 */
@RestController
@RequestMapping("/api/v1/simulador/propostas")
public class EnvioPropostaController {

    private final EnvioPropostaService envio;

    public EnvioPropostaController(EnvioPropostaService envio) {
        this.envio = envio;
    }

    @PostMapping
    public ResponseEntity<EnvioPropostaService.Enviada> enviar(@AuthenticationPrincipal UsuarioLogado usuario,
                                                              @RequestBody @Valid EnvioPropostaDto dados) {
        return ResponseEntity.status(201).body(envio.enviar(usuario, dados));
    }
}
