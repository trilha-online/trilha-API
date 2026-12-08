package online.trilha.api.negocio;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import online.trilha.api.checklist.ChecklistDto;
import online.trilha.api.checklist.ChecklistService;
import online.trilha.api.ficha.FichaCompradorDto;
import online.trilha.api.ficha.FichaService;
import online.trilha.api.ficha.FichaVendedorDto;
import online.trilha.api.parcela.ParcelaDto;
import online.trilha.api.parcela.ParcelaService;
import online.trilha.api.repasse.RepasseService;
import online.trilha.api.repasse.RepassesDto;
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
    private final ParcelaService parcelas;
    private final RepasseService repasses;
    private final RecorteService recortes;
    private final CancelamentoService cancelamentos;
    private final online.trilha.api.parcela.CobrancaService cobrancas;

    public NegocioController(NegocioService negocios, ChecklistService checklists, FichaService fichas,
                             ParcelaService parcelas, RepasseService repasses, RecorteService recortes,
                            CancelamentoService cancelamentos,
                            online.trilha.api.parcela.CobrancaService cobrancas) {
        this.negocios = negocios;
        this.checklists = checklists;
        this.fichas = fichas;
        this.parcelas = parcelas;
        this.repasses = repasses;
        this.recortes = recortes;
        this.cancelamentos = cancelamentos;
        this.cobrancas = cobrancas;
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

    @GetMapping("/{id}/parcelas")
    public List<ParcelaDto> parcelas(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return parcelas.doNegocio(recortes.de(usuario), id);
    }

    @GetMapping("/{id}/repasses")
    public RepassesDto repasses(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return repasses.doNegocio(recortes.de(usuario), id);
    }

    /** Só a Trilha. Devolve o negócio já cancelado. */
    @org.springframework.web.bind.annotation.PostMapping("/{id}/cancelar")
    public NegocioDetalheDto cancelar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                      @org.springframework.web.bind.annotation.RequestBody
                                      @jakarta.validation.Valid CancelamentoDto dados) {
        var r = recortes.de(usuario);
        cancelamentos.cancelar(r, id, dados);
        // Decisão de 08/dez: as cobranças em aberto no Asaas são canceladas lá também,
        // depois do cancelamento gravado (falha no Asaas fica registrada na parcela).
        cobrancas.cancelarCobrancasAbertas(id);
        return negocios.detalhe(r, id);
    }
}
