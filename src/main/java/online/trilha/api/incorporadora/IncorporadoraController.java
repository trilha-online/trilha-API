package online.trilha.api.incorporadora;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/incorporadoras")
@SecurityRequirement(name = "bearer-key")
public class IncorporadoraController {

    private final IncorporadoraService incorporadoras;
    private final OpcaoPagamentoService opcoes;
    private final RecorteService recortes;

    public IncorporadoraController(IncorporadoraService incorporadoras, OpcaoPagamentoService opcoes,
                                   RecorteService recortes) {
        this.incorporadoras = incorporadoras;
        this.opcoes = opcoes;
        this.recortes = recortes;
    }

    @GetMapping
    public List<IncorporadoraDto> listar(@AuthenticationPrincipal UsuarioLogado usuario) {
        return incorporadoras.listar(recortes.de(usuario));
    }

    @GetMapping("/{id}")
    public IncorporadoraDto buscar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return incorporadoras.buscar(recortes.de(usuario), id);
    }

    @GetMapping("/{id}/opcoes-pagamento")
    public List<OpcaoPagamentoDto> opcoesDePagamento(@AuthenticationPrincipal UsuarioLogado usuario,
                                                     @PathVariable UUID id) {
        return incorporadoras.opcoesDePagamento(recortes.de(usuario), id);
    }

    /** Troca o padrão de opções da incorporadora (e, se vier, a comissão dela). */
    @PutMapping("/{id}/opcoes-pagamento")
    public List<OpcaoPagamentoDto> salvarOpcoesDePagamento(@AuthenticationPrincipal UsuarioLogado usuario,
                                                           @PathVariable UUID id,
                                                           @RequestBody @Valid SalvarOpcoesDto dados) {
        return opcoes.salvarPadrao(recortes.de(usuario), id, dados);
    }
}
