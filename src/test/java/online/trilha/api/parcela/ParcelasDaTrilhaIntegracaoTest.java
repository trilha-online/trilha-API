package online.trilha.api.parcela;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.checklist.ChecklistItem;
import online.trilha.api.checklist.ChecklistItemRepository;
import online.trilha.api.checklist.ChecklistStatus;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioRepository;
import online.trilha.api.negocio.NegocioStatus;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.proposta.PropostaCorretorRepository;
import online.trilha.api.proposta.PropostaRepository;
import online.trilha.api.repasse.Repasse;
import online.trilha.api.repasse.RepasseBeneficiario;
import online.trilha.api.repasse.RepasseRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * As parcelas nascem quando a trilha começa. O negócio é aberto pela Trilha
 * (rota de negociação), com a receita real do checklist, e a trilha começa
 * quando a última tarefa é dispensada pela API — o mesmo caminho de produção.
 * Incorporadora A com a opção padrão (20% de entrada, sem ato, 24 meses),
 * unidades de R$ 600 mil, corretor P vinculado e o Parceiro Trilha X.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ParcelasDaTrilhaIntegracaoTest extends BaseIntegracaoTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    private CenarioDeAcesso cenario;
    @Autowired
    private ChecklistItemRepository tarefas;
    @Autowired
    private NegocioRepository negocios;
    @Autowired
    private PropostaRepository propostas;
    @Autowired
    private PropostaCorretorRepository divisoes;
    @Autowired
    private ParcelaRepository parcelas;
    @Autowired
    private RepasseRepository repasses;

    private String tokenAdmin, tokenVendedor;
    private Parceiro p, x;
    private Empreendimento a1;

    @BeforeAll
    void montarCenario() {
        Conta vendedor = cenario.conta(ContaTipo.incorporadora);
        Incorporadora incA = cenario.incorporadora(vendedor);
        cenario.opcao(incA, 1);
        p = cenario.corretor(cenario.conta(ContaTipo.parceiro), incA);
        x = cenario.corretor(cenario.conta(ContaTipo.parceiro), null);
        a1 = cenario.empreendimento(incA, true);
        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
        tokenVendedor = cenario.token(vendedor);
    }

    @Test
    void quandoATrilhaComecaAs24ParcelasNascemDivididas() {
        UUID id = negociar("\"ordem\": 1, \"parceiroId\": \"" + p.getId() + "\"");
        assertThat(parcelas.doNegocio(id)).isEmpty();

        comecarATrilha(id);

        List<Parcela> lista = parcelas.doNegocio(id);
        assertThat(lista).extracting(Parcela::getNumero).containsExactlyElementsOf(sequencia(1, 24));
        var condicao = JSON.readTree(propostas.findById(negocios.findById(id).orElseThrow().getProposta().getId())
                .orElseThrow().getCondicao());

        // Datas: a 1ª no dia 10 do mês seguinte, as outras de mês em mês.
        LocalDate primeiro = Vencimentos.primeiroPadrao(OffsetDateTime.now(), 10);
        assertThat(lista.get(0).getVencimento()).isEqualTo(primeiro);
        assertThat(lista.get(23).getVencimento()).isEqualTo(primeiro.plusMonths(23));
        assertThat(negocios.findById(id).orElseThrow().getPrimeiroVencimento()).isEqualTo(primeiro);

        // A 1ª leva a "primeiraParcela" da condição; todas já divididas, fechando ao centavo.
        assertThat(lista.get(0).getValor()).isEqualByComparingTo(condicao.get("primeiraParcela").decimalValue());
        assertThat(lista).allSatisfy(parcela -> assertThat(parcela.getValorVendedor()
                .add(parcela.getValorCorretores()).add(parcela.getValorTrilha())).isEqualByComparingTo(parcela.getValor()));

        // A comissão inteira do negócio vai para o principal, somando as 24 parcelas.
        assertThat(soma(repassesDe(id, RepasseBeneficiario.corretor, p.getId())))
                .isEqualByComparingTo(condicao.get("comissaoTotal").decimalValue());
        assertThat(repassesDe(id, RepasseBeneficiario.vendedor, null)).hasSize(24);
    }

    @Test
    void comAtoEDivisaoOAtoVaiParaOVendedorECadaCorretorRecebeOTotalDele() {
        String especial = "\"especial\": {\"valorImovel\": 550000, \"percentualEntrada\": 25, \"percentualAto\": 5, "
                + "\"prazoMeses\": 30, \"percentualComissao\": 6, \"corretores\": ["
                + "{\"parceiroId\": \"" + p.getId() + "\", \"pontos\": 3.6, \"principal\": true},"
                + "{\"parceiroId\": \"" + x.getId() + "\", \"pontos\": 2.4, \"principal\": false}]}";
        UUID id = negociar(especial);
        comecarATrilha(id);

        List<Parcela> lista = parcelas.doNegocio(id);
        assertThat(lista).extracting(Parcela::getNumero).containsExactlyElementsOf(sequencia(0, 30));

        Parcela ato = lista.get(0);
        Negocio n = negocios.findById(id).orElseThrow();
        assertThat(ato.getValor()).isEqualByComparingTo(propostas.findById(n.getProposta().getId()).orElseThrow().getValorAto());
        assertThat(ato.getVencimento()).isEqualTo(Vencimentos.doAto(OffsetDateTime.now()));
        assertThat(ato.getValorVendedor()).isEqualByComparingTo(ato.getValor());

        for (var d : divisoes.daProposta(n.getProposta().getId())) {
            assertThat(soma(repassesDe(id, RepasseBeneficiario.corretor, d.getParceiro().getId())))
                    .isEqualByComparingTo(d.getValorTotal());
        }
    }

    @Test
    void vendaDiretaNaoTemRepasseDeCorretorEVoltarAoFechamentoNaoDuplica() {
        UUID id = negociar("\"ordem\": 1");
        ChecklistItem ultima = comecarATrilha(id);
        assertThat(repassesDe(id, RepasseBeneficiario.corretor, null)).isEmpty();
        assertThat(parcelas.doNegocio(id)).allSatisfy(parcela ->
                assertThat(parcela.getValorCorretores()).isEqualByComparingTo(BigDecimal.ZERO));
        int repassesAntes = repassesDoNegocio(id).size();

        // Reabrir uma tarefa volta ao fechamento; fechar de novo não recria nada.
        postComToken(rotaTarefa(id, ultima) + "/reabrir", null, tokenAdmin);
        assertThat(negocios.findById(id).orElseThrow().getStatus()).isEqualTo(NegocioStatus.em_fechamento);
        postComToken(rotaTarefa(id, ultima) + "/dispensar", "{\"motivo\": \"Nao se aplica\"}", tokenAdmin);

        assertThat(negocios.findById(id).orElseThrow().getStatus()).isEqualTo(NegocioStatus.em_jornada);
        assertThat(parcelas.doNegocio(id)).hasSize(24);
        assertThat(repassesDoNegocio(id)).hasSize(repassesAntes);
    }

    @Test
    void aTrilhaTrocaAsDatasEnquantoNadaFoiCobradoNemPago() {
        UUID id = negociar("\"ordem\": 1, \"parceiroId\": \"" + p.getId() + "\"");
        comecarATrilha(id);
        String rota = "/api/v1/negocios/" + id + "/primeiro-vencimento";

        assertThat(putComToken(rota, "{\"data\": \"2027-03-20\"}", tokenVendedor).getStatusCode().value()).isEqualTo(403);

        ResponseEntity<String> trocada = putComToken(rota, "{\"data\": \"2027-03-20\"}", tokenAdmin);
        assertThat(trocada.getStatusCode().value()).as(trocada.getBody()).isEqualTo(200);
        List<Parcela> lista = parcelas.doNegocio(id);
        assertThat(lista.get(0).getVencimento()).isEqualTo(LocalDate.of(2027, 3, 20));
        assertThat(lista.get(1).getVencimento()).isEqualTo(LocalDate.of(2027, 4, 10));

        Parcela quinta = lista.get(4);
        quinta.setStatus(ParcelaStatus.paga);
        quinta.setPagoEm(OffsetDateTime.now());
        parcelas.saveAndFlush(quinta);
        assertThat(putComToken(rota, "{\"data\": \"2027-05-20\"}", tokenAdmin).getBody()).contains("cobrada ou paga");
        assertThat(putComToken(rota, "{}", tokenAdmin).getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void oAtoTrocaDeDataSozinho() {
        String especial = "\"especial\": {\"valorImovel\": 600000, \"percentualEntrada\": 20, \"percentualAto\": 5, "
                + "\"prazoMeses\": 24, \"percentualComissao\": 6}";
        UUID id = negociar(especial);
        comecarATrilha(id);
        LocalDate primeiraAntes = parcelas.doNegocio(id).get(1).getVencimento();

        ResponseEntity<String> trocada = putComToken("/api/v1/negocios/" + id + "/vencimento-ato",
                "{\"data\": \"2027-01-05\"}", tokenAdmin);

        assertThat(trocada.getStatusCode().value()).as(trocada.getBody()).isEqualTo(200);
        List<Parcela> lista = parcelas.doNegocio(id);
        assertThat(lista.get(0).getVencimento()).isEqualTo(LocalDate.of(2027, 1, 5));
        assertThat(lista.get(1).getVencimento()).isEqualTo(primeiraAntes);
        assertThat(negocios.findById(id).orElseThrow().getAtoVencimento()).isEqualTo(LocalDate.of(2027, 1, 5));
    }

    // ---------------------------------------------------------------- apoio

    /** Abre o negócio pela rota de negociação e devolve o id dele. */
    private UUID negociar(String condicao) {
        Imovel unidade = cenario.imovel(a1, ImovelStatus.disponivel);
        String json = "{\"empreendimentoId\": \"" + a1.getId() + "\", \"imovelId\": \"" + unidade.getId() + "\", "
                + condicao + ", \"comprador\": {\"nome\": \"Comprador Teste\", \"cpf\": \"" + cpf() + "\", "
                + "\"email\": \"comprador@trilha.test\", \"telefone\": \"53999990000\"}}";
        ResponseEntity<String> aberta = postComToken("/api/v1/negociacoes", json, tokenAdmin);
        assertThat(aberta.getStatusCode().value()).as(aberta.getBody()).isEqualTo(201);
        return UUID.fromString(campo(aberta.getBody(), "negocioId"));
    }

    /** Dispensa, pela API, todas as tarefas da receita. Devolve a última. */
    private ChecklistItem comecarATrilha(UUID negocioId) {
        List<ChecklistItem> lista = tarefas.doNegocio(negocioId);
        assertThat(lista).isNotEmpty();
        for (ChecklistItem t : lista) {
            if (t.getStatus() != ChecklistStatus.pendente) continue;
            ResponseEntity<String> r = postComToken(rotaTarefa(negocioId, t) + "/dispensar",
                    "{\"motivo\": \"Teste\"}", tokenAdmin);
            assertThat(r.getStatusCode().value()).as(r.getBody()).isEqualTo(200);
        }
        assertThat(negocios.findById(negocioId).orElseThrow().getStatus()).isEqualTo(NegocioStatus.em_jornada);
        return lista.get(lista.size() - 1);
    }

    private static String rotaTarefa(UUID negocioId, ChecklistItem t) {
        return "/api/v1/negocios/" + negocioId + "/tarefas/" + t.getId();
    }

    private List<Repasse> repassesDoNegocio(UUID negocioId) {
        return repasses.findAll().stream().filter(r -> r.getNegocio().getId().equals(negocioId)).toList();
    }

    /** Os repasses de um beneficiário; corretor nulo = qualquer corretor. */
    private List<Repasse> repassesDe(UUID negocioId, RepasseBeneficiario quem, UUID corretor) {
        return repassesDoNegocio(negocioId).stream()
                .filter(r -> r.getBeneficiario() == quem)
                .filter(r -> corretor == null || (r.getParceiro() != null && r.getParceiro().getId().equals(corretor)))
                .toList();
    }

    private static BigDecimal soma(List<Repasse> lista) {
        return lista.stream().map(Repasse::getValor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static List<Integer> sequencia(int de, int ate) {
        return java.util.stream.IntStream.rangeClosed(de, ate).boxed().toList();
    }

    private static String cpf() {
        int[] d = new int[11];
        do {
            for (int i = 0; i < 9; i++) d[i] = ThreadLocalRandom.current().nextInt(10);
        } while (d[0] == d[1] && d[1] == d[2]);
        for (int k = 9; k <= 10; k++) {
            int s = 0;
            for (int i = 0; i < k; i++) s += d[i] * (k + 1 - i);
            int resto = (s * 10) % 11;
            d[k] = resto == 10 ? 0 : resto;
        }
        StringBuilder b = new StringBuilder();
        for (int v : d) b.append(v);
        return b.toString();
    }
}
