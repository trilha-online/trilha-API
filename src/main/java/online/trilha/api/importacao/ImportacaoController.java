package online.trilha.api.importacao;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import online.trilha.api.importacao.ImportacaoFormularios.*;
import online.trilha.api.infra.acesso.RecorteService;
import online.trilha.api.infra.security.UsuarioLogado;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** Importação de estoque por IA. Só o admin da Trilha. */
@RestController
@RequestMapping("/api/v1/importacoes")
@SecurityRequirement(name = "bearer-key")
public class ImportacaoController {

    private final ImportacaoService importacoes;
    private final EnvioDeImportacaoService envio;
    private final RecorteService recortes;

    public ImportacaoController(ImportacaoService importacoes, EnvioDeImportacaoService envio,
                                RecorteService recortes) {
        this.importacoes = importacoes;
        this.envio = envio;
        this.recortes = recortes;
    }

    /**
     * Envia a tabela de estoque (PDF, imagem, planilha ou texto) para a IA ler.
     * Responde quando a leitura termina: aguardando_revisao com as linhas, ou
     * erro com o motivo (OCUPADA|... = IA congestionada, tentar mais tarde).
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportacaoDto> enviar(@AuthenticationPrincipal UsuarioLogado usuario,
                                                @RequestParam(required = false) UUID incorporadoraId,
                                                @RequestParam(required = false) String contexto,
                                                @RequestParam(required = false) MultipartFile arquivo) {
        return ResponseEntity.status(201).body(envio.enviar(recortes.de(usuario), incorporadoraId, contexto, arquivo));
    }

    @GetMapping
    public List<ImportacaoDto> listar(@AuthenticationPrincipal UsuarioLogado usuario) {
        return importacoes.listar(recortes.de(usuario));
    }

    /** A tela de conferência: linhas, alertas e o plano. */
    @GetMapping("/{id}")
    public ImportacaoDto detalhe(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return importacoes.detalhe(recortes.de(usuario), id);
    }

    @PutMapping("/{id}/empreendimento")
    public ImportacaoDto vincular(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                  @RequestBody Vincular dados) {
        return importacoes.vincular(recortes.de(usuario), id, dados);
    }

    @PatchMapping("/{id}/linhas/{linhaId}")
    public ImportacaoDto alterarLinha(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id,
                                      @PathVariable UUID linhaId, @RequestBody AlterarLinha dados) {
        return importacoes.alterarLinha(recortes.de(usuario), id, linhaId, dados);
    }

    @PostMapping("/{id}/aplicar")
    public Aplicada aplicar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return importacoes.aplicar(recortes.de(usuario), id);
    }

    @PostMapping("/{id}/descartar")
    public ImportacaoDto descartar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable UUID id) {
        return importacoes.descartar(recortes.de(usuario), id);
    }
}
