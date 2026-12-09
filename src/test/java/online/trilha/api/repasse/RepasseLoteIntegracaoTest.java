package online.trilha.api.repasse;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.aviso.AvisoRepository;
import online.trilha.api.comum.ChavePixTipo;
import online.trilha.api.configfinanceiro.ConfigFinanceiro;
import online.trilha.api.configfinanceiro.ConfigFinanceiroRepository;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.ficha.FichaVendedor;
import online.trilha.api.ficha.FichaVendedorRepository;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraTipo;
import online.trilha.api.infra.asaas.AsaasDeTeste;
import online.trilha.api.infra.asaas.ClienteAsaas;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.parceiro.ParceiroRepository;
import online.trilha.api.parcela.Parcela;
import online.trilha.api.rotina.RotinaRepasseService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lotes de repasse: montar (um Pix por pessoa), enviar pelo Asaas de mentira e
 * os três botões da tela de Repasses. Cada teste começa sem repasse pronto
 * fora de lote nem lote preparado de outros testes.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RepasseLoteIntegracaoTest extends BaseIntegracaoTest {

    private static final String EMAIL_DO_CORRETOR = "Corretor.Pix@Trilha.test";

    @Autowired
    private CenarioDeAcesso cenario;
    @Autowired
    private RepasseRepository repasses;
    @Autowired
    private RepasseLoteRepository lotes;
    @Autowired
    private ParceiroRepository parceiros;
    @Autowired
    private ConfigFinanceiroRepository config;
    @Autowired
    private AvisoRepository avisos;
    @Autowired
    private AsaasDeTeste asaas;
    @Autowired
    private RotinaRepasseService rotina;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private FichaVendedorRepository fichas;

    /** Número da próxima parcela: um negócio não tem duas parcelas com o mesmo número. */
    private int numero = 1;

    private String tokenAdmin, tokenVendedor;
    private Incorporadora incA;
    private Parceiro p;
    private Empreendimento a1;

    @BeforeAll
    void montarCenario() {
        Conta vendedor = cenario.conta(ContaTipo.incorporadora);
        incA = cenario.incorporadora(vendedor);
        incA.setChavePix("11.222.333/0001-81");
        incA.setChavePixTipo(ChavePixTipo.cnpj);
        incA = cenario.salvar(incA);
        p = cenario.corretor(cenario.conta(ContaTipo.parceiro), incA);
        a1 = cenario.empreendimento(incA, true);
        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
        tokenVendedor = cenario.token(vendedor);
    }

    @BeforeEach
    void comecarLimpoELigado() {
        jdbc.update("update repasse set status = 'cancelado' where status = 'pronto' and lote_id is null");
        jdbc.update("update repasse_lote set status = 'concluido' where status in ('preparado', 'enviando')");
        p = parceiros.findById(p.getId()).orElseThrow();
        p.setChavePix(EMAIL_DO_CORRETOR);
        p.setChavePixTipo(null);
        p = parceiros.saveAndFlush(p);
        ligarRepasse(true);
    }

    @AfterEach
    void desligar() {
        ligarRepasse(false);
    }

    @Test
    void montaUmLotePorPessoaEEnviaOPix() {
        Negocio n = negocio();
        Repasse v1 = pronto(n, null, "5500.00");
        Repasse c1 = pronto(n, p, "450.00");
        Repasse v2 = pronto(n, null, "5500.00");
        Repasse c2 = pronto(n, p, "450.00");
        Repasse zero = pronto(n, p, "0.00");
        Repasse doCancelado = pronto(cenario.cancelar(negocio(), "desistiu"), null, "5500.00");

        ResponseEntity<String> r = postComToken("/api/v1/repasses/gerar-agora", null, tokenAdmin);
        assertThat(r.getStatusCode().value()).as(r.getBody()).isEqualTo(200);

        RepasseLote doVendedor = loteDe(v1);
        RepasseLote doCorretor = loteDe(c1);
        assertThat(loteDe(v2).getId()).isEqualTo(doVendedor.getId());
        assertThat(loteDe(c2).getId()).isEqualTo(doCorretor.getId());
        assertThat(doVendedor.getValor()).isEqualByComparingTo("11000.00");
        assertThat(doCorretor.getValor()).isEqualByComparingTo("900.00");
        assertThat(doVendedor.getStatus()).isEqualTo(LoteStatus.enviado);
        assertThat(doVendedor.getAsaasTransferenciaId()).startsWith("tra_");
        assertThat(doVendedor.getNomeBeneficiario()).isEqualTo(incA.getNome());
        assertThat(doVendedor.getChavePixTipo()).isEqualTo("CNPJ");
        assertThat(repasses.findById(v1.getId()).orElseThrow().getStatus()).isEqualTo(RepasseStatus.enviado);

        ClienteAsaas.DadosTransferencia pedido = transferenciaDo(doCorretor);
        assertThat(pedido.tipo()).isEqualTo(ClienteAsaas.TipoChave.EMAIL);
        assertThat(pedido.valor()).isEqualByComparingTo("900.00");
        assertThat(pedido.descricao()).contains("2 parcela(s)");

        Repasse z = repasses.findById(zero.getId()).orElseThrow();
        assertThat(z.getStatus()).isEqualTo(RepasseStatus.concluido);
        assertThat(z.getLote()).isNull();
        Repasse c = repasses.findById(doCancelado.getId()).orElseThrow();
        assertThat(c.getStatus()).isEqualTo(RepasseStatus.pronto);
        assertThat(c.getLote()).isNull();

        // Um segundo "gerar agora" não manda nada de novo.
        int antes = asaas.transferencias().size();
        postComToken("/api/v1/repasses/gerar-agora", null, tokenAdmin);
        assertThat(asaas.transferencias()).hasSize(antes);
    }

    @Test
    void semChaveFalhaAvisaODonoEDepoisDeCorrigirSai() {
        p.setChavePix("  ");
        p = parceiros.saveAndFlush(p);
        Repasse c = pronto(negocio(), p, "450.00");

        rotina.rodar(LocalDate.now(), true);
        RepasseLote l = loteDe(c);
        assertThat(l.getStatus()).isEqualTo(LoteStatus.falhou);
        assertThat(l.getErro()).contains("não tem chave Pix");
        assertThat(repasses.findById(c.getId()).orElseThrow().getStatus()).isEqualTo(RepasseStatus.falhou);
        assertThat(avisos.existsByChave("pix-recusada-dono:" + l.getId())).isTrue();

        p.setChavePix(EMAIL_DO_CORRETOR);
        p = parceiros.saveAndFlush(p);
        ResponseEntity<String> r = postComToken("/api/v1/repasses/lotes/" + l.getId() + "/enviar", null, tokenAdmin);
        assertThat(r.getStatusCode().value()).as(r.getBody()).isEqualTo(200);
        RepasseLote depois = lotes.findById(l.getId()).orElseThrow();
        assertThat(depois.getStatus()).isEqualTo(LoteStatus.enviado);
        assertThat(depois.getTentativas()).isEqualTo(2);
        assertThat(depois.getHistorico()).contains("\"tentativa\"").contains("não tem chave Pix");
        assertThat(repasses.findById(c.getId()).orElseThrow().getStatus()).isEqualTo(RepasseStatus.enviado);

        assertThat(postComToken("/api/v1/repasses/lotes/" + l.getId() + "/enviar", null, tokenAdmin)
                .getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void respostaIncertaPedeConferenciaAntesDeReenviar() {
        Repasse c = pronto(negocio(), p, "450.00");
        asaas.falharCom("Tempo esgotado falando com o Asaas.");

        rotina.rodar(LocalDate.now(), true);
        RepasseLote l = loteDe(c);
        assertThat(l.getStatus()).isEqualTo(LoteStatus.verificar);
        String enviar = "/api/v1/repasses/lotes/" + l.getId() + "/enviar";
        assertThat(postComToken(enviar, null, tokenAdmin).getStatusCode().value()).isEqualTo(422);

        ResponseEntity<String> conferido = postComToken("/api/v1/repasses/lotes/" + l.getId() + "/nao-saiu", null, tokenAdmin);
        assertThat(conferido.getStatusCode().value()).as(conferido.getBody()).isEqualTo(200);
        assertThat(lotes.findById(l.getId()).orElseThrow().getErro()).contains("Conferido no Asaas por");

        asaas.recusarTransferenciaCom("Saldo insuficiente para realizar a transferência.");
        ResponseEntity<String> recusada = postComToken(enviar, null, tokenAdmin);
        assertThat(recusada.getStatusCode().value()).isEqualTo(200);
        assertThat(recusada.getBody()).contains("falhou").contains("Saldo insuficiente");
        assertThat(lotes.findById(l.getId()).orElseThrow().getStatus()).isEqualTo(LoteStatus.falhou);
        assertThat(avisos.existsByChave("pix-recusada-dono:" + l.getId())).isFalse();

        assertThat(postComToken(enviar, null, tokenAdmin).getStatusCode().value()).isEqualTo(200);
        assertThat(lotes.findById(l.getId()).orElseThrow().getStatus()).isEqualTo(LoteStatus.enviado);
        assertThat(postComToken("/api/v1/repasses/lotes/" + l.getId() + "/nao-saiu", null, tokenAdmin)
                .getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void noProprietarioPfAChaveDaFichaVenceADoCadastro() {
        Conta dona = cenario.conta(ContaTipo.incorporadora);
        Incorporadora pf = cenario.incorporadora(dona);
        pf.setTipo(IncorporadoraTipo.proprietario_pf);
        pf.setRespNome("Maria Proprietária");
        pf.setChavePix("maria@trilha.test");
        pf.setChavePixTipo(ChavePixTipo.email);
        pf = cenario.salvar(pf);
        Negocio n = cenario.emTrilha(cenario.negocio(cenario.proposta(
                cenario.imovel(cenario.empreendimento(pf, true), ImovelStatus.em_trilha), p)));
        FichaVendedor ficha = cenario.fichaVendedor(n);
        ficha.setChavePix(" 529.982.247-25 ");
        fichas.saveAndFlush(ficha);
        Repasse v = pronto(n, null, "5500.00");

        rotina.rodar(LocalDate.now(), true);

        RepasseLote l = loteDe(v);
        assertThat(l.getStatus()).isEqualTo(LoteStatus.enviado);
        assertThat(l.getNomeBeneficiario()).isEqualTo("Maria Proprietária");
        ClienteAsaas.DadosTransferencia pedido = transferenciaDo(l);
        assertThat(pedido.tipo()).isEqualTo(ClienteAsaas.TipoChave.CPF);
        assertThat(pedido.chave()).isEqualTo("529.982.247-25");
    }

    @Test
    void rotinaSoNaJanelaComOInterruptorESoltaOsPresos() {
        Repasse c = pronto(negocio(), p, "450.00");

        assertThat(rotina.rodar(LocalDate.of(2026, 12, 10), false).motivo()).isEqualTo("fora da janela de repasse");
        assertThat(repasses.findById(c.getId()).orElseThrow().getLote()).isNull();

        ligarRepasse(false);
        assertThat(rotina.rodar(LocalDate.of(2026, 12, 13), false).motivo()).isEqualTo("repasse desligado");
        assertThat(postComToken("/api/v1/repasses/gerar-agora", null, tokenAdmin).getStatusCode().value()).isEqualTo(422);
        ligarRepasse(true);

        RepasseLote preso = cenario.lote(incA, null, pronto(negocio(), null, "5500.00"));
        jdbc.update("update repasse_lote set status = 'enviando', updated_at = now() - interval '20 minutes' where id = ?",
                preso.getId());

        RotinaRepasseService.Resumo resumo = rotina.rodar(LocalDate.of(2026, 12, 13), false);
        assertThat(resumo.executou()).isTrue();
        assertThat(resumo.presosParaVerificar()).isEqualTo(1);
        assertThat(lotes.findById(preso.getId()).orElseThrow().getStatus()).isEqualTo(LoteStatus.verificar);
        assertThat(loteDe(c).getStatus()).isEqualTo(LoteStatus.enviado);
    }

    @Test
    void soATrilhaOperaRepasses() {
        Repasse c = pronto(negocio(), p, "450.00");
        assertThat(postComToken("/api/v1/repasses/gerar-agora", null, tokenVendedor).getStatusCode().value()).isEqualTo(403);
        rotina.rodar(LocalDate.now(), true);
        UUID lote = loteDe(c).getId();
        assertThat(postComToken("/api/v1/repasses/lotes/" + lote + "/enviar", null, tokenVendedor)
                .getStatusCode().value()).isEqualTo(403);
        assertThat(postComToken("/api/v1/repasses/lotes/" + lote + "/nao-saiu", null, tokenVendedor)
                .getStatusCode().value()).isEqualTo(403);
    }

    // ---------------------------------------------------------------- apoio

    private Negocio negocio() {
        return cenario.emTrilha(cenario.negocio(cenario.proposta(cenario.imovel(a1, ImovelStatus.em_trilha), p)));
    }

    private Repasse pronto(Negocio n, Parceiro corretor, String valor) {
        Parcela parcela = cenario.parcela(n, numero++, true);
        return cenario.repasse(parcela, corretor, valor, RepasseStatus.pronto);
    }

    private RepasseLote loteDe(Repasse r) {
        RepasseLote l = repasses.findById(r.getId()).orElseThrow().getLote();
        assertThat(l).as("o repasse entrou num lote").isNotNull();
        return lotes.findById(l.getId()).orElseThrow();
    }

    private ClienteAsaas.DadosTransferencia transferenciaDo(RepasseLote l) {
        List<ClienteAsaas.DadosTransferencia> doLote = asaas.transferencias().stream()
                .filter(t -> t.referencia().equals(l.getId().toString())).toList();
        assertThat(doLote).hasSize(1);
        return doLote.get(0);
    }

    private void ligarRepasse(boolean ligar) {
        ConfigFinanceiro cfg = config.findById(true).orElseThrow();
        cfg.setRepasseLigado(ligar);
        config.saveAndFlush(cfg);
    }
}
