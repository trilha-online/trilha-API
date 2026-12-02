package online.trilha.api.checklist;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * As escritas de uma tarefa do checklist. Toda rota devolve o checklist inteiro
 * já atualizado, do jeito que quem pediu enxerga — a tela troca tudo de uma vez.
 */
@RestController
@RequestMapping("/api/v1/negocios/{negocioId}/tarefas/{tarefaId}")
@SecurityRequirement(name = "bearer-key")
public class TarefaController {

    private final TarefaService tarefas;
    private final ChecklistService checklists;
    private final RecorteService recortes;

    public TarefaController(TarefaService tarefas, ChecklistService checklists, RecorteService recortes) {
        this.tarefas = tarefas;
        this.checklists = checklists;
        this.recortes = recortes;
    }

    @PostMapping("/concluir")
    public ChecklistDto concluir(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID negocioId,
                                 @PathVariable UUID tarefaId,
                                 @RequestBody(required = false) @Valid TarefaFormularios.Conclusao dados) {
        RecorteDeAcesso r = recortes.de(usuario);
        tarefas.concluir(r, negocioId, tarefaId, dados);
        return checklists.doNegocio(r, negocioId);
    }

    @PostMapping("/veredito")
    public ChecklistDto veredito(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID negocioId,
                                 @PathVariable UUID tarefaId, @RequestBody @Valid TarefaFormularios.Veredito dados) {
        RecorteDeAcesso r = recortes.de(usuario);
        tarefas.registrarVeredito(r, negocioId, tarefaId, dados);
        return checklists.doNegocio(r, negocioId);
    }

    @PostMapping("/dispensar")
    public ChecklistDto dispensar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID negocioId,
                                  @PathVariable UUID tarefaId, @RequestBody @Valid TarefaFormularios.Dispensa dados) {
        RecorteDeAcesso r = recortes.de(usuario);
        tarefas.dispensar(r, negocioId, tarefaId, dados);
        return checklists.doNegocio(r, negocioId);
    }

    @PostMapping("/reabrir")
    public ChecklistDto reabrir(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID negocioId,
                                @PathVariable UUID tarefaId) {
        RecorteDeAcesso r = recortes.de(usuario);
        tarefas.reabrir(r, negocioId, tarefaId);
        return checklists.doNegocio(r, negocioId);
    }

    @PutMapping("/validade")
    public ChecklistDto validade(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID negocioId,
                                 @PathVariable UUID tarefaId, @RequestBody @Valid TarefaFormularios.Validade dados) {
        RecorteDeAcesso r = recortes.de(usuario);
        tarefas.definirValidade(r, negocioId, tarefaId, dados);
        return checklists.doNegocio(r, negocioId);
    }

    @PutMapping("/referencia")
    public ChecklistDto referencia(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID negocioId,
                                   @PathVariable UUID tarefaId, @RequestBody TarefaFormularios.Referencia dados) {
        RecorteDeAcesso r = recortes.de(usuario);
        tarefas.salvarReferencia(r, negocioId, tarefaId, dados);
        return checklists.doNegocio(r, negocioId);
    }
}
