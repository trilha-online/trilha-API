package online.trilha.api.infra.asaas;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import online.trilha.api.configfinanceiro.AsaasAmbiente;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * O Asaas de verdade, por HTTP. O AMBIENTE vem do banco
 * (config_financeiro.asaas_ambiente) e a CHAVE da variável ASAAS_API_KEY. As
 * duas precisam concordar: chave de teste ($aact_hmlg_) só fala com o sandbox,
 * chave real ($aact_prod_) só com a produção. Se não baterem, nada é enviado —
 * a trava contra cobrar cliente de verdade achando que era teste.
 */
@Component
public class AsaasHttp implements ClienteAsaas {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Map<AsaasAmbiente, String> URL = Map.of(
            AsaasAmbiente.sandbox, "https://api-sandbox.asaas.com/v3",
            AsaasAmbiente.producao, "https://api.asaas.com/v3");
    private static final Map<AsaasAmbiente, String> PREFIXO = Map.of(
            AsaasAmbiente.sandbox, "$aact_hmlg_",
            AsaasAmbiente.producao, "$aact_prod_");

    private final String chave;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public AsaasHttp(@Value("${api.asaas.chave:}") String chave) {
        this.chave = chave == null ? "" : chave.trim();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Cliente(String id, Boolean deleted) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Clientes(List<Cliente> data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Pagamento(String id, String status, String invoiceUrl, Boolean deleted) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Pagamentos(List<Pagamento> data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Erro(String description) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Erros(List<Erro> errors) {
    }

    @Override
    public String garantirCliente(AsaasAmbiente ambiente, DadosCliente d) {
        String cpf = d.cpf().replaceAll("\\D", "");
        Clientes achados = JSON.readValue(chamar(ambiente, "GET", "/customers?cpfCnpj=" + cpf + "&limit=10", null),
                Clientes.class);
        if (achados.data() != null) {
            for (Cliente c : achados.data()) if (!Boolean.TRUE.equals(c.deleted())) return c.id();
        }
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("name", d.nome());
        corpo.put("cpfCnpj", cpf);
        corpo.put("email", d.email());
        corpo.put("mobilePhone", d.telefone().replaceAll("\\D", ""));
        corpo.put("externalReference", d.compradorId());
        // Quem avisa o comprador da cobrança é o próprio Asaas (e-mail e SMS).
        corpo.put("notificationDisabled", false);
        return JSON.readValue(chamar(ambiente, "POST", "/customers", corpo), Cliente.class).id();
    }

    @Override
    public Cobranca garantirCobranca(AsaasAmbiente ambiente, DadosCobranca d) {
        Pagamentos achadas = JSON.readValue(chamar(ambiente, "GET",
                "/payments?externalReference=" + URLEncoder.encode(d.parcelaId(), StandardCharsets.UTF_8) + "&limit=10",
                null), Pagamentos.class);
        if (achadas.data() != null) {
            for (Pagamento p : achadas.data()) {
                if (!Boolean.TRUE.equals(p.deleted())) return new Cobranca(p.id(), p.status(), p.invoiceUrl());
            }
        }
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("customer", d.clienteId());
        corpo.put("billingType", "PIX");
        corpo.put("value", d.valor());
        corpo.put("dueDate", d.vencimento().toString());
        corpo.put("description", d.descricao().length() > 500 ? d.descricao().substring(0, 500) : d.descricao());
        corpo.put("externalReference", d.parcelaId());
        // Multa: percentual sobre a parcela, uma vez. Juros: % ao mês, pro rata.
        corpo.put("fine", Map.of("value", d.multaPercentual(), "type", "PERCENTAGE"));
        corpo.put("interest", Map.of("value", d.jurosMensal()));
        Pagamento p = JSON.readValue(chamar(ambiente, "POST", "/payments", corpo), Pagamento.class);
        return new Cobranca(p.id(), p.status(), p.invoiceUrl());
    }

    @Override
    public void cancelarCobranca(AsaasAmbiente ambiente, String cobrancaId) {
        chamar(ambiente, "DELETE", "/payments/" + URLEncoder.encode(cobrancaId, StandardCharsets.UTF_8), null);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Transfer(String id, String status) {
    }

    @Override
    public Transferencia criarTransferencia(AsaasAmbiente ambiente, DadosTransferencia d) {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("value", d.valor());
        corpo.put("operationType", "PIX");
        corpo.put("pixAddressKey", online.trilha.api.repasse.ChavesPix.normalizar(d.chave(), d.tipo()));
        corpo.put("pixAddressKeyType", d.tipo().name());
        corpo.put("description", d.descricao().length() > 140 ? d.descricao().substring(0, 140) : d.descricao());
        corpo.put("externalReference", d.referencia());
        Transfer t = JSON.readValue(chamar(ambiente, "POST", "/transfers", corpo), Transfer.class);
        return new Transferencia(t.id(), t.status());
    }

    // ------------------------------------------------------------------ apoio

    private String chamar(AsaasAmbiente ambiente, String metodo, String caminho, Object corpo) {
        conferirChave(ambiente);
        HttpRequest.Builder pedido = HttpRequest.newBuilder(URI.create(URL.get(ambiente) + caminho))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                // Obrigatório para contas criadas depois de 13/06/2024.
                .header("User-Agent", "Trilha-API/1.0")
                .header("access_token", chave);
        HttpRequest.BodyPublisher conteudo = corpo == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(corpo));
        pedido.method(metodo, conteudo);

        HttpResponse<String> resposta;
        try {
            resposta = http.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new AsaasException("Não consegui falar com o Asaas (" + e.getMessage() + ").");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AsaasException("A conversa com o Asaas foi interrompida.");
        }

        if (resposta.statusCode() / 100 != 2) {
            String descricao = "";
            try {
                Erros erros = JSON.readValue(resposta.body(), Erros.class);
                if (erros.errors() != null) {
                    descricao = erros.errors().stream().map(Erro::description).filter(x -> x != null && !x.isBlank())
                            .collect(Collectors.joining(" · "));
                }
            } catch (RuntimeException ignorada) {
                // resposta que não é JSON: fica a mensagem genérica
            }
            throw new AsaasException(descricao.isBlank()
                    ? "O Asaas recusou a operação (HTTP " + resposta.statusCode() + ")." : descricao, resposta.statusCode());
        }
        return resposta.body();
    }

    private void conferirChave(AsaasAmbiente ambiente) {
        if (chave.isBlank()) throw new AsaasException("A chave do Asaas não está configurada (ASAAS_API_KEY).");
        AsaasAmbiente outro = ambiente == AsaasAmbiente.sandbox ? AsaasAmbiente.producao : AsaasAmbiente.sandbox;
        if (chave.startsWith(PREFIXO.get(outro))) {
            throw new AsaasException(ambiente == AsaasAmbiente.sandbox
                    ? "A chave configurada é da conta REAL do Asaas, mas o sistema está em modo de teste. Nada foi enviado."
                    : "A chave configurada é do SANDBOX, mas o sistema está em produção. Nada foi enviado.");
        }
    }
}
