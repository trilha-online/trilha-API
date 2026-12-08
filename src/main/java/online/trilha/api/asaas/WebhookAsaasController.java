package online.trilha.api.asaas;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/**
 * Os avisos do Asaas: POST /api/v1/asaas/webhook. Rota PÚBLICA (o Asaas não
 * tem sessão): a única porta é o token secreto cadastrado no Asaas junto com a
 * URL, que vem em todo aviso no cabeçalho asaas-access-token.
 *
 * Respostas, e por quê (as mesmas do painel):
 *   401  token errado ou não configurado — o Asaas não deve insistir num endereço errado
 *   400  corpo que não é JSON
 *   500  banco fora do ar — o aviso NÃO foi gravado, e o Asaas reenvia
 *   200  todo o resto, inclusive erro de processamento: o aviso já está gravado
 *        com o motivo, e responder erro faria o Asaas reenviar em loop até
 *        pausar a fila (15 falhas seguidas).
 */
@RestController
@RequestMapping("/api/v1/asaas")
public class WebhookAsaasController {

    private final WebhookAsaasService webhook;
    private final String token;

    public WebhookAsaasController(WebhookAsaasService webhook, @Value("${api.asaas.webhook-token:}") String token) {
        this.webhook = webhook;
        this.token = token == null ? "" : token.trim();
    }

    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Object>> receber(@RequestHeader(value = "asaas-access-token", required = false)
                                                       String recebido, @RequestBody(required = false) String corpo) {
        if (!confere(recebido)) return ResponseEntity.status(401).body(Map.of("ok", false));
        var evento = corpo == null ? java.util.Optional.<WebhookAsaasService.Evento>empty() : webhook.ler(corpo);
        if (evento.isEmpty()) return ResponseEntity.badRequest().body(Map.of("ok", false, "erro", "corpo inválido"));
        return ResponseEntity.ok(Map.of("ok", true, "resultado", webhook.processar(evento.get(), corpo)));
    }

    /** Comparação em tempo constante: não dá para adivinhar o token pela demora da resposta. */
    private boolean confere(String recebido) {
        if (token.isEmpty() || recebido == null) return false;
        return MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), recebido.getBytes(StandardCharsets.UTF_8));
    }
}
