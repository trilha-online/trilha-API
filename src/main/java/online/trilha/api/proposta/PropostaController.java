package online.trilha.api.proposta;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/propostas")
@SecurityRequirement(name = "bearer-key")
public class PropostaController {

    private final PropostaService propostas;
    private final DecisaoPropostaService decisoes;
    private final RecorteService recortes;

    public PropostaController(PropostaService propostas, DecisaoPropostaService decisoes, RecorteService recortes) {
        this.propostas = propostas;
        this.decisoes = decisoes;
        this.recortes = recortes;
    }

    /** O motivo da decisão, opcional. Na recusa, é o que o corretor recebe para conversar com o cliente. */
    public record Decisao(String motivo) {
    }

    @GetMapping
    public List<PropostaDto> listar(@AuthenticationPrincipal UsuarioLogado usuario) {
        return propostas.listar(recortes.de(usuario));
    }

    @GetMapping("/{id}")
    public PropostaDto buscar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return propostas.buscar(recortes.de(usuario), id);
    }

    /** Aceita: abre o negócio, tira a unidade do estoque e copia o checklist. Só a Trilha. */
    @PostMapping("/{id}/aceitar")
    public DecisaoPropostaService.Aceita aceitar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                                 @RequestBody(required = false) Decisao dados) {
        return decisoes.aceitar(recortes.de(usuario), id, dados == null ? null : dados.motivo());
    }

    @PostMapping("/{id}/recusar")
    public PropostaDto recusar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                               @RequestBody(required = false) Decisao dados) {
        return decisoes.recusar(recortes.de(usuario), id, dados == null ? null : dados.motivo());
    }
}
