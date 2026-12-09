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
    private final ComissaoDoCorretorService comissoes;
    private final RecorteService recortes;

    public CorretorController(CorretorService corretores, ComissaoDoCorretorService comissoes,
                              RecorteService recortes) {
        this.corretores = corretores;
        this.comissoes = comissoes;
        this.recortes = recortes;
    }

    /** A visão consolidada do próprio corretor: todos os negócios dele na trilha, com a comissão. */
    @GetMapping("/minha-comissao")
    public ComissaoDoCorretorDto minhaComissao(@AuthenticationPrincipal UsuarioLogado usuario) {
        return comissoes.minha(recortes.de(usuario));
    }

    /** A mesma visão de um corretor: a Trilha abre a de qualquer um; o corretor, só a dele. */
    @GetMapping("/{id}/comissao")
    public ComissaoDoCorretorDto comissao(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return comissoes.de(recortes.de(usuario), id);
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
