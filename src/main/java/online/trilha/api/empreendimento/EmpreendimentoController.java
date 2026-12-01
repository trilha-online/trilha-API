package online.trilha.api.empreendimento;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import online.trilha.api.condicao.CondicaoService;
import online.trilha.api.condicao.CondicoesDoImovelDto;
import online.trilha.api.imovel.ImovelDto;
import online.trilha.api.imovel.ImovelService;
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
@RequestMapping("/api/v1/empreendimentos")
@SecurityRequirement(name = "bearer-key")
public class EmpreendimentoController {

    private final EmpreendimentoService empreendimentos;
    private final ImovelService imoveis;
    private final CondicaoService condicoes;
    private final RecorteService recortes;

    public EmpreendimentoController(EmpreendimentoService empreendimentos, ImovelService imoveis,
                                    CondicaoService condicoes, RecorteService recortes) {
        this.empreendimentos = empreendimentos;
        this.imoveis = imoveis;
        this.condicoes = condicoes;
        this.recortes = recortes;
    }

    @GetMapping
    public List<EmpreendimentoDto> listar(@AuthenticationPrincipal UsuarioLogado usuario) {
        return empreendimentos.listar(recortes.de(usuario)).stream().map(EmpreendimentoDto::new).toList();
    }

    @GetMapping("/{id}")
    public EmpreendimentoDto buscar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return new EmpreendimentoDto(empreendimentos.buscar(recortes.de(usuario), id));
    }

    @GetMapping("/{id}/imoveis")
    public List<ImovelDto> imoveis(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return imoveis.listarDoEmpreendimento(recortes.de(usuario), id).stream().map(ImovelDto::new).toList();
    }

    @GetMapping("/{id}/imoveis/{imovelId}/condicoes")
    public CondicoesDoImovelDto condicoes(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                          @PathVariable UUID imovelId) {
        return condicoes.doImovel(recortes.de(usuario), id, imovelId);
    }
}
