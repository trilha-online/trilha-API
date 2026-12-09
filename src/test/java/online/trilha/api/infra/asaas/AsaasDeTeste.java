package online.trilha.api.infra.asaas;

import online.trilha.api.configfinanceiro.AsaasAmbiente;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * O Asaas de mentira dos testes automáticos: guarda clientes e cobranças em
 * memória, com a mesma regra de "nunca duas vezes" (cliente pelo CPF, cobrança
 * pela referência). Pode ser mandado falhar, para testar o caminho do erro.
 */
@Component
@Primary
public class AsaasDeTeste implements ClienteAsaas {

    private final Map<String, String> clientesPorCpf = new ConcurrentHashMap<>();
    private final Map<String, Cobranca> cobrancasPorParcela = new ConcurrentHashMap<>();
    private final List<String> criadas = new CopyOnWriteArrayList<>();
    private final Set<String> canceladas = ConcurrentHashMap.newKeySet();
    private final Set<String> recusarCancelamento = ConcurrentHashMap.newKeySet();
    private volatile String falha;
    private volatile String recusaDeTransferencia;
    private final List<DadosTransferencia> transferencias = new CopyOnWriteArrayList<>();

    /** A próxima chamada ao Asaas falha com esta mensagem. */
    public void falharCom(String mensagem) {
        this.falha = mensagem;
    }

    /** O Asaas recusa cancelar esta cobrança (ex.: já foi paga lá). */
    public void recusarCancelar(String cobrancaId) {
        recusarCancelamento.add(cobrancaId);
    }

    /** A próxima transferência é RECUSADA (4xx: certeza de que não saiu) com esta mensagem. */
    public void recusarTransferenciaCom(String mensagem) {
        this.recusaDeTransferencia = mensagem;
    }

    /** As transferências pedidas, na ordem. */
    public List<DadosTransferencia> transferencias() {
        return List.copyOf(transferencias);
    }

    public long quantasCriadasPara(String parcelaId) {
        return criadas.stream().filter(parcelaId::equals).count();
    }

    public boolean cancelada(String cobrancaId) {
        return canceladas.contains(cobrancaId);
    }

    @Override
    public String garantirCliente(AsaasAmbiente ambiente, DadosCliente dados) {
        falharSePedido();
        return clientesPorCpf.computeIfAbsent(dados.cpf(), cpf -> "cus_" + cpf);
    }

    @Override
    public Cobranca garantirCobranca(AsaasAmbiente ambiente, DadosCobranca dados) {
        falharSePedido();
        return cobrancasPorParcela.computeIfAbsent(dados.parcelaId(), parcela -> {
            criadas.add(parcela);
            String id = "pay_" + parcela.substring(0, 8);
            return new Cobranca(id, "PENDING", "https://sandbox.asaas.test/i/" + id);
        });
    }

    @Override
    public void cancelarCobranca(AsaasAmbiente ambiente, String cobrancaId) {
        falharSePedido();
        if (recusarCancelamento.contains(cobrancaId)) {
            throw new AsaasException("Não é possível remover uma cobrança já recebida.");
        }
        canceladas.add(cobrancaId);
    }

    @Override
    public Transferencia criarTransferencia(AsaasAmbiente ambiente, DadosTransferencia dados) {
        falharSePedido();
        String r = recusaDeTransferencia;
        if (r != null) {
            recusaDeTransferencia = null;
            throw new AsaasException(r, 400);
        }
        transferencias.add(dados);
        return new Transferencia("tra_" + transferencias.size() + "_" + dados.referencia().substring(0, 8), "PENDING");
    }

    private void falharSePedido() {
        String f = falha;
        if (f != null) {
            falha = null;
            throw new AsaasException(f);
        }
    }
}
