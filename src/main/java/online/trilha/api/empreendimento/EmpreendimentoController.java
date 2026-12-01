package online.trilha.api.empreendimento;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import online.trilha.api.condicao.CondicaoService;
import online.trilha.api.condicao.CondicoesDoImovelDto;
import online.trilha.api.imovel.ImovelDto;
import online.trilha.api.imovel.ImovelService;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import online.trilha.api.opcaopagamento.OpcaoPagamentoDto;
import online.trilha.api.opcaopagamento.OpcaoPagamentoService;
import online.trilha.api.opcaopagamento.SalvarOpcoesDto;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/empreendimentos")
@SecurityRequirement(name = "bearer-key")
public class EmpreendimentoController {

    private final EmpreendimentoService empreendimentos;
    private final ImovelService imoveis;
    private final CondicaoService condicoes;
    private final OpcaoPagamentoService opcoes;
    private final RecorteService recortes;

    public EmpreendimentoController(EmpreendimentoService empreendimentos, ImovelService imoveis,
                                    CondicaoService condicoes, OpcaoPagamentoService opcoes,
                                    RecorteService recortes) {
        this.empreendimentos = empreendimentos;
        this.imoveis = imoveis;
        this.condicoes = condicoes;
        this.opcoes = opcoes;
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

    /** Troca as opções próprias do empreendimento. Lista vazia = volta a usar o padrão da incorporadora. */
    @PutMapping("/{id}/opcoes-pagamento")
    public List<OpcaoPagamentoDto> salvarOpcoesDePagamento(@AuthenticationPrincipal UsuarioLogado usuario,
                                                           @PathVariable UUID id,
                                                           @RequestBody @Valid SalvarOpcoesDto dados) {
        return opcoes.salvarDoEmpreendimento(recortes.de(usuario), id, dados);
    }
}
