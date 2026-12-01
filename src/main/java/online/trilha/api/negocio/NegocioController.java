package online.trilha.api.negocio;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import online.trilha.api.checklist.ChecklistDto;
import online.trilha.api.checklist.ChecklistService;
import online.trilha.api.ficha.FichaCompradorDto;
import online.trilha.api.ficha.FichaService;
import online.trilha.api.ficha.FichaVendedorDto;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/negocios")
@SecurityRequirement(name = "bearer-key")
public class NegocioController {

    private final NegocioService negocios;
    private final ChecklistService checklists;
    private final FichaService fichas;
    private final RecorteService recortes;

    public NegocioController(NegocioService negocios, ChecklistService checklists, FichaService fichas,
                             RecorteService recortes) {
        this.negocios = negocios;
        this.checklists = checklists;
        this.fichas = fichas;
        this.recortes = recortes;
    }

    @GetMapping
    public List<NegocioDto> listar(@AuthenticationPrincipal UsuarioLogado usuario) {
        return negocios.listar(recortes.de(usuario));
    }

    @GetMapping("/{id}")
    public NegocioDetalheDto detalhe(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return negocios.detalhe(recortes.de(usuario), id);
    }

    @GetMapping("/{id}/checklist")
    public ChecklistDto checklist(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return checklists.doNegocio(recortes.de(usuario), id);
    }

    @GetMapping("/{id}/ficha-comprador")
    public FichaCompradorDto fichaComprador(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return fichas.doComprador(recortes.de(usuario), id);
    }

    @GetMapping("/{id}/ficha-vendedor")
    public FichaVendedorDto fichaVendedor(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return fichas.doVendedor(recortes.de(usuario), id);
    }
}
