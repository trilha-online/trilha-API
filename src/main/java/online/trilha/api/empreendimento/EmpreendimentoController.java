package online.trilha.api.empreendimento;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import online.trilha.api.condicao.CondicaoService;
import online.trilha.api.condicao.CondicoesDoImovelDto;
import online.trilha.api.imovel.ImovelDto;
import online.trilha.api.imovel.ImovelEscritaService;
import online.trilha.api.imovel.ImovelFormDto;
import online.trilha.api.imovel.ImovelService;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import online.trilha.api.opcaopagamento.OpcaoPagamentoDto;
import online.trilha.api.opcaopagamento.OpcaoPagamentoService;
import online.trilha.api.opcaopagamento.SalvarOpcoesDto;
import org.springframework.http.ResponseEntity;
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
    private final EmpreendimentoEscritaService escrita;
    private final ImovelEscritaService escritaImoveis;
    private final RecorteService recortes;

    public EmpreendimentoController(EmpreendimentoService empreendimentos, ImovelService imoveis,
                                    CondicaoService condicoes, OpcaoPagamentoService opcoes,
                                    EmpreendimentoEscritaService escrita, ImovelEscritaService escritaImoveis,
                                    RecorteService recortes) {
        this.escrita = escrita;
        this.escritaImoveis = escritaImoveis;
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

    @PostMapping
    public ResponseEntity<EmpreendimentoDto> criar(@AuthenticationPrincipal UsuarioLogado usuario,
                                                   @RequestBody @Valid EmpreendimentoFormDto dados) {
        var criado = escrita.criar(recortes.de(usuario), dados);
        // 201 quando nasce; 200 quando o local do proprietário PF já existia e foi reaproveitado.
        return ResponseEntity.status(criado.novo() ? 201 : 200).body(new EmpreendimentoDto(criado.empreendimento()));
    }

    @PutMapping("/{id}")
    public EmpreendimentoDto editar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                   @RequestBody @Valid EmpreendimentoFormDto dados) {
        return new EmpreendimentoDto(escrita.editar(recortes.de(usuario), id, dados));
    }

    /** Tirar do ar ou devolver. Só o admin. */
    @PatchMapping("/{id}/ativo")
    public EmpreendimentoDto definirAtivo(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                         @RequestBody @Valid AtivoDto dados) {
        return new EmpreendimentoDto(escrita.definirAtivo(recortes.de(usuario), id, dados.ativo()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        escrita.excluir(recortes.de(usuario), id);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------- unidades

    @PostMapping("/{id}/imoveis")
    public ResponseEntity<ImovelDto> criarImovel(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                                 @RequestBody @Valid ImovelFormDto dados) {
        return ResponseEntity.status(201).body(new ImovelDto(escritaImoveis.criar(recortes.de(usuario), id, dados)));
    }

    @PutMapping("/{id}/imoveis/{imovelId}")
    public ImovelDto editarImovel(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                  @PathVariable UUID imovelId, @RequestBody @Valid ImovelFormDto dados) {
        return new ImovelDto(escritaImoveis.editar(recortes.de(usuario), id, imovelId, dados));
    }

    @DeleteMapping("/{id}/imoveis/{imovelId}")
    public ResponseEntity<Void> excluirImovel(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                              @PathVariable UUID imovelId) {
        escritaImoveis.excluir(recortes.de(usuario), id, imovelId);
        return ResponseEntity.noContent().build();
    }
}
