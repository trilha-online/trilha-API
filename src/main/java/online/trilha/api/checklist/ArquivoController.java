package online.trilha.api.checklist;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/**
 * Os anexos do fechamento. Enviar, remover e trocar a marcação devolvem o
 * checklist atualizado. Abrir devolve um link que vale 60 segundos: a tela pede
 * um link novo a cada clique, e a permissão é conferida de novo a cada vez.
 */
@RestController
@SecurityRequirement(name = "bearer-key")
public class ArquivoController {

    private final ArquivoService arquivos;
    private final ChecklistService checklists;
    private final RecorteService recortes;

    public ArquivoController(ArquivoService arquivos, ChecklistService checklists, RecorteService recortes) {
        this.arquivos = arquivos;
        this.checklists = checklists;
        this.recortes = recortes;
    }

    public record MarcarPessoa(ArquivoPessoa pessoa) {
    }

    @PostMapping(value = "/api/v1/negocios/{negocioId}/tarefas/{tarefaId}/arquivos",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ChecklistDto> enviar(@AuthenticationPrincipal UsuarioLogado usuario,
                                               @PathVariable UUID negocioId, @PathVariable UUID tarefaId,
                                               @RequestParam("arquivo") MultipartFile arquivo,
                                               @RequestParam(value = "pessoa", required = false) ArquivoPessoa pessoa) {
        RecorteDeAcesso r = recortes.de(usuario);
        arquivos.enviar(r, negocioId, tarefaId, arquivo, pessoa);
        return ResponseEntity.status(201).body(checklists.doNegocio(r, negocioId));
    }

    @GetMapping("/api/v1/arquivos/{id}/link")
    public ArquivoService.Link link(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                    @RequestParam(defaultValue = "false") boolean baixar) {
        return arquivos.link(recortes.de(usuario), id, baixar);
    }

    @DeleteMapping("/api/v1/arquivos/{id}")
    public ChecklistDto remover(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        RecorteDeAcesso r = recortes.de(usuario);
        return checklists.doNegocio(r, arquivos.remover(r, id));
    }

    @PatchMapping("/api/v1/arquivos/{id}/pessoa")
    public ChecklistDto marcarPessoa(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                     @RequestBody MarcarPessoa dados) {
        RecorteDeAcesso r = recortes.de(usuario);
        return checklists.doNegocio(r, arquivos.marcarPessoa(r, id, dados.pessoa()));
    }
}
