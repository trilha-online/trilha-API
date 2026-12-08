package online.trilha.api.parcela;

import online.trilha.api.comprador.Comprador;
import online.trilha.api.comprador.CompradorRepository;
import online.trilha.api.configfinanceiro.AsaasAmbiente;
import online.trilha.api.configfinanceiro.ConfigFinanceiro;
import online.trilha.api.configfinanceiro.ConfigFinanceiroRepository;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.asaas.AsaasException;
import online.trilha.api.infra.asaas.ClienteAsaas;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioRepository;
import online.trilha.api.negocio.NegocioService;
import online.trilha.api.negocio.NegocioStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Cobrar uma parcela no Asaas — o lib/cobranca.ts do painel. As travas, na ordem:
 *   1. parcela paga não se cobra;
 *   2. parcela já cobrada devolve a mesma cobrança (nunca duas);
 *   3. parcela sem divisão não se cobra — sem divisão não há repasse certo;
 *   4. só trilha em andamento (negócio em jornada);
 *   5. na conta REAL do Asaas, só negócio liberado para cobrança;
 *   6. vencimento no passado: o Asaas recusa, e a mensagem diz o que fazer.
 *
 * A parcela fica travada durante a conversa com o Asaas (ver cobrar). Se a
 * API cair no meio, a próxima tentativa reencontra a mesma cobrança no Asaas
 * pela referência externa.
 *
 * Também aqui: cancelar no Asaas as cobranças em aberto de um negócio
 * cancelado (decisão de 08/dez — o painel não fazia).
 */
@Service
public class CobrancaService {

    private static final Logger LOG = LoggerFactory.getLogger(CobrancaService.class);

    /** Como a cobrança removida fica marcada na parcela (o Asaas não tem um status para isso). */
    static final String CANCELADA_NO_ASAAS = "DELETED";

    private final NegocioService negocios;
    private final NegocioRepository negocioRepo;
    private final ParcelaRepository parcelas;
    private final CompradorRepository compradores;
    private final ConfigFinanceiroRepository config;
    private final ClienteAsaas asaas;
    private final TransactionTemplate transacao;
    private final TransactionTemplate leitura;

    public CobrancaService(NegocioService negocios, NegocioRepository negocioRepo, ParcelaRepository parcelas,
                           CompradorRepository compradores, ConfigFinanceiroRepository config, ClienteAsaas asaas,
                           PlatformTransactionManager transacoes) {
        this.negocios = negocios;
        this.negocioRepo = negocioRepo;
        this.parcelas = parcelas;
        this.compradores = compradores;
        this.config = config;
        this.asaas = asaas;
        this.transacao = new TransactionTemplate(transacoes);
        this.leitura = new TransactionTemplate(transacoes);
        this.leitura.setReadOnly(true);
    }

    public record Gerada(String link) {
    }

    /** O botão "Gerar cobrança". Só a Trilha. */
    public Gerada cobrarPelaTrilha(RecorteDeAcesso recorte, UUID parcelaId) {
        leitura.executeWithoutResult(s -> {
            Parcela p = parcelas.findById(parcelaId)
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Parcela não encontrada."));
            try {
                negocios.visivel(recorte, p.getNegocio().getId());
            } catch (RecursoNaoEncontradoException e) {
                throw new RecursoNaoEncontradoException("Parcela não encontrada.");
            }
            if (!recorte.admin()) throw new SemPermissaoException("Só a Trilha opera cobranças.");
        });
        return cobrar(parcelaId);
    }

    /**
     * O coração, sem conferir quem pediu: quem chama já conferiu (o botão; a
     * rotina diária). A parcela fica TRAVADA durante toda a conversa com o
     * Asaas: um segundo pedido ao mesmo tempo (dois cliques, ou o clique e a
     * rotina) espera, e quando entra a parcela já tem a cobrança — devolve a
     * mesma. Sem a trava, os dois procurariam no Asaas, não achariam nada e os
     * dois criariam (o painel tinha essa brecha).
     */
    public Gerada cobrar(UUID parcelaId) {
        Resultado r = transacao.execute(s -> {
            Parcela p = parcelas.travar(parcelaId)
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Parcela não encontrada."));
            Pedido pedido = pedido(p);
            if (pedido.jaCobrada()) return new Resultado(pedido.linkExistente(), null);
            try {
                String clienteId = pedido.clienteId();
                if (clienteId == null) {
                    clienteId = asaas.garantirCliente(pedido.ambiente(), pedido.cliente());
                    String id = clienteId;
                    compradores.findById(pedido.compradorId()).ifPresent(c -> c.setAsaasClienteId(id));
                }
                ClienteAsaas.Cobranca cobranca = asaas.garantirCobranca(pedido.ambiente(), new ClienteAsaas.DadosCobranca(
                        clienteId, parcelaId.toString(), pedido.valor(), pedido.vencimento(), pedido.descricao(),
                        pedido.multa(), pedido.juros()));
                p.setAsaasCobrancaId(cobranca.id());
                p.setAsaasStatus(cobranca.status());
                p.setAsaasLink(cobranca.link());
                p.setCobrancaGeradaEm(OffsetDateTime.now());
                p.setCobrancaErro(null);
                return new Resultado(cobranca.link(), null);
            } catch (AsaasException e) {
                // A falha fica gravada na parcela (a transação confirma), e só depois vira 502.
                p.setCobrancaErro(e.getMessage());
                return new Resultado(null, e.getMessage());
            }
        });
        if (r.erro() != null) throw new AsaasException(r.erro());
        return new Gerada(r.link());
    }

    private record Resultado(String link, String erro) {
    }

    /** Liberar (ou bloquear) o negócio para cobrança na conta real do Asaas. Só a Trilha. */
    public void cobrancaAutomatica(RecorteDeAcesso recorte, UUID negocioId, boolean ligar) {
        transacao.executeWithoutResult(s -> {
            negocioRepo.travar(negocioId);
            Negocio n = negocios.visivel(recorte, negocioId);
            if (!recorte.admin()) throw new SemPermissaoException("Só a Trilha opera cobranças.");
            n.setCobrancaAutomatica(ligar);
        });
    }

    /**
     * Negócio cancelado: as cobranças em aberto no Asaas são removidas lá. As
     * parcelas pagas ficam como estão. Falha numa parcela não para as outras:
     * fica registrada nela (cobranca_erro) para a Trilha resolver no Asaas.
     * Chamado depois que o cancelamento já foi gravado.
     */
    public void cancelarCobrancasAbertas(UUID negocioId) {
        record Aberta(UUID parcelaId, String cobrancaId) {
        }
        List<Aberta> abertas = leitura.execute(s -> parcelas.doNegocio(negocioId).stream()
                .filter(p -> p.getStatus() == ParcelaStatus.aberta && p.getAsaasCobrancaId() != null
                        && !CANCELADA_NO_ASAAS.equals(p.getAsaasStatus()))
                .map(p -> new Aberta(p.getId(), p.getAsaasCobrancaId())).toList());
        if (abertas.isEmpty()) return;
        AsaasAmbiente ambiente = leitura.execute(s -> configuracao().getAsaasAmbiente());

        for (Aberta a : abertas) {
            String erro = null;
            try {
                asaas.cancelarCobranca(ambiente, a.cobrancaId());
            } catch (AsaasException e) {
                erro = "Negócio cancelado, mas não consegui cancelar a cobrança no Asaas: " + e.getMessage();
                LOG.warn("Cobrança {} da parcela {} não foi cancelada no Asaas: {}", a.cobrancaId(), a.parcelaId(), e.getMessage());
            }
            String resultado = erro;
            transacao.executeWithoutResult(s -> parcelas.findById(a.parcelaId()).ifPresent(p -> {
                if (resultado == null) {
                    p.setAsaasStatus(CANCELADA_NO_ASAAS);
                    p.setCobrancaErro(null);
                } else {
                    p.setCobrancaErro(resultado);
                }
            }));
        }
    }

    // ------------------------------------------------------------------ regras

    private record Pedido(String linkExistente, boolean jaCobrada, AsaasAmbiente ambiente, UUID compradorId,
                          String clienteId, ClienteAsaas.DadosCliente cliente, BigDecimal valor, LocalDate vencimento,
                          String descricao, BigDecimal multa, BigDecimal juros) {
    }

    /** As travas e tudo o que o Asaas precisa, da parcela já travada. */
    private Pedido pedido(Parcela p) {
        ConfigFinanceiro cfg = configuracao();
        Negocio n = p.getNegocio();

        if (p.getStatus() == ParcelaStatus.paga) throw new RegraDeNegocioException("Esta parcela já está paga.");
        if (p.getAsaasCobrancaId() != null) {
            return new Pedido(p.getAsaasLink(), true, null, null, null, null, null, null, null, null, null);
        }
        if (p.getValorVendedor() == null) {
            throw new RegraDeNegocioException(
                    "Esta parcela ainda não tem a divisão entre vendedor e corretores. Nada foi cobrado.");
        }
        if (n.getStatus() != NegocioStatus.em_jornada) {
            throw new RegraDeNegocioException("Só se cobra parcela de trilha em andamento.");
        }
        if (cfg.getAsaasAmbiente() == AsaasAmbiente.producao && !n.isCobrancaAutomatica()) {
            throw new RegraDeNegocioException("Esta trilha não está liberada para cobrança na conta real do Asaas. "
                    + "Libere-a antes, no quadro de cobrança.");
        }
        if (p.getVencimento().isBefore(LocalDate.now(Vencimentos.BRASILIA))) {
            throw new RegraDeNegocioException("O vencimento desta parcela já passou, e o Asaas não aceita cobrança "
                    + "com data no passado. Ajuste o primeiro vencimento da trilha ou marque a parcela como paga, "
                    + "se ela foi paga por fora.");
        }
        Comprador c = n.getComprador();
        if (c == null) throw new RegraDeNegocioException("A trilha não tem comprador vinculado.");

        Integer prazo = n.getProposta() == null ? null : n.getProposta().getPrazoMeses();
        String descricao = "Trilha · " + n.getImovel().getIdentificacao() + " · " + n.getEmpreendimento().getNome()
                + " · " + rotulo(p.getNumero(), prazo);
        return new Pedido(null, false, cfg.getAsaasAmbiente(), c.getId(), c.getAsaasClienteId(),
                new ClienteAsaas.DadosCliente(c.getId().toString(), c.getNome(), c.getCpf(), c.getEmail(), c.getTelefone()),
                p.getValor(), p.getVencimento(), descricao, cfg.getMultaPercentual(), cfg.getJurosMensal());
    }

    private ConfigFinanceiro configuracao() {
        return config.findById(true).orElseThrow(() -> new RegraDeNegocioException("As regras do financeiro não foram encontradas."));
    }

    /** O nome da parcela para gente ler (rotuloParcela do painel). */
    static String rotulo(int numero, Integer prazo) {
        if (numero == 0) return "ato";
        return prazo != null && prazo > 0 ? "parcela " + numero + "/" + prazo : "parcela " + numero;
    }
}
