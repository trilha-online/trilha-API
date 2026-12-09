package online.trilha.api.infra.asaas;

import online.trilha.api.configfinanceiro.AsaasAmbiente;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A conversa com o Asaas — o lib/asaas.ts do painel. Atrás desta interface: a
 * implementação HTTP de verdade, e nos testes automáticos um Asaas de mentira.
 *
 * NUNCA DUAS VEZES: toda cobrança leva a referência externa = id da parcela, e
 * antes de criar a implementação procura por ela; o cliente é procurado pelo
 * CPF. Uma tentativa que criou no Asaas e caiu antes de gravar aqui é
 * reencontrada, não duplicada.
 */
public interface ClienteAsaas {

    record DadosCliente(String compradorId, String nome, String cpf, String email, String telefone) {
    }

    record DadosCobranca(String clienteId, String parcelaId, BigDecimal valor, LocalDate vencimento,
                         String descricao, BigDecimal multaPercentual, BigDecimal jurosMensal) {
    }

    record Cobranca(String id, String status, String link) {
    }

    /** O id do cliente no Asaas, criando se for preciso. */
    String garantirCliente(AsaasAmbiente ambiente, DadosCliente dados);

    /** A cobrança Pix desta parcela, criando se for preciso. */
    Cobranca garantirCobranca(AsaasAmbiente ambiente, DadosCobranca dados);

    /** Remove uma cobrança ainda não paga. O Asaas recusa se ela já foi paga. */
    void cancelarCobranca(AsaasAmbiente ambiente, String cobrancaId);

    /** Tipo da chave no formato do Asaas. */
    enum TipoChave { CPF, CNPJ, EMAIL, PHONE, EVP }

    /** @param referencia o id do lote */
    record DadosTransferencia(java.math.BigDecimal valor, String chave, TipoChave tipo, String descricao,
                              String referencia) {
    }

    record Transferencia(String id, String status) {
    }

    /**
     * Pede um Pix. NÃO é idempotente do lado do Asaas: a garantia de "uma vez
     * só" é a trava do lote no nosso banco. Com a validação por SMS ligada na
     * conta, a transferência nasce pendente e só sai quando alguém aprova no Asaas.
     */
    Transferencia criarTransferencia(AsaasAmbiente ambiente, DadosTransferencia dados);
}
