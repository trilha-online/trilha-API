package online.trilha.api.autenticacao;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class AutenticacaoController {

    private final AutenticacaoService autenticacao;

    public AutenticacaoController(AutenticacaoService autenticacao) {
        this.autenticacao = autenticacao;
    }

    @PostMapping("/login")
    public TokenDto entrar(@RequestBody @Valid LoginDto dados) {
        return autenticacao.entrar(dados);
    }

    /** Quem sou eu: o front usa para saber quem está logado e qual o papel. */
    @GetMapping("/eu")
    @SecurityRequirement(name = "bearer-key")
    public UsuarioLogado eu(@AuthenticationPrincipal UsuarioLogado usuario) {
        return usuario;
    }
}
