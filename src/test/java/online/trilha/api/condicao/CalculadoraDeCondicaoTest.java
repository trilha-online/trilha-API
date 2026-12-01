package online.trilha.api.condicao;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A calculadora de condição contra o painel atual.
 *
 * As tabelas em src/test/resources/conferencia foram geradas rodando a própria
 * lib/pagamento.ts do painel (ferramentas/conferencia/gerar.ts): 4.800
 * condições e 686 divisões de comissão, com valores fixos e sorteados, cinco
 * prazos, quatro comissões, com e sem ato, inclusive condições em que a
 * comissão não cabe. O Java tem de dar o mesmo centavo em todos os campos.
 */
class CalculadoraDeCondicaoTest {

    private static final String[] CAMPOS = {"base", "entrada", "ato", "totalNaTrilha", "saldoFinanciar", "gestao",
            "parcela", "primeiraParcela", "temSobra", "comissaoTotal", "comissaoMensal", "incorporadoraNaTrilha",
            "incorporadoraMensal", "incorporadoraTotal", "comissaoCabe"};

    @Test
    void todaCondicaoDaTabelaDoPainelBateCentavoPorCentavo() throws Exception {
        List<String> diferencas = new ArrayList<>();
        List<String[]> linhas = ler("/conferencia/condicao.csv");

        for (String[] c : linhas) {
            Condicao r = calcular(c);
            String[] java = {txt(r.base()), txt(r.entrada()), txt(r.ato()), txt(r.totalNaTrilha()),
                    txt(r.saldoFinanciar()), txt(r.gestao()), txt(r.parcela()), txt(r.primeiraParcela()),
                    String.valueOf(r.temSobra()), txt(r.comissaoTotal()), txt(r.comissaoMensal()),
                    txt(r.incorporadoraNaTrilha()), txt(r.incorporadoraMensal()), txt(r.incorporadoraTotal()),
                    String.valueOf(r.comissaoCabe())};
            for (int i = 0; i < java.length; i++) {
                if (!java[i].equals(c[5 + i])) {
                    diferencas.add(String.join(";", c).substring(0, 40) + "... " + CAMPOS[i]
                            + ": painel=" + c[5 + i] + " java=" + java[i]);
                }
            }
        }

        assertThat(linhas).hasSize(4800);
        assertThat(diferencas).as("diferenças em relação ao painel").isEmpty();
    }

    @Test
    void todaDivisaoDeComissaoDaTabelaDoPainelBate() throws Exception {
        List<String> diferencas = new ArrayList<>();
        List<String[]> linhas = ler("/conferencia/divisao-comissao.csv");

        for (String[] c : linhas) {
            List<DivisaoComissao.Fatia> fatias = new ArrayList<>();
            for (String pontos : c[5].split("\\|")) {
                fatias.add(new DivisaoComissao.Fatia(UUID.randomUUID(), new BigDecimal(pontos)));
            }
            DivisaoComissao d = CalculadoraDeCondicao.dividirComissao(calcular(c), fatias);

            String totais = String.join("|", d.corretores().stream().map(p -> txt(p.total())).toList());
            String mensais = String.join("|", d.corretores().stream().map(p -> txt(p.mensal())).toList());
            boolean igual = totais.equals(c[6]) && mensais.equals(c[7])
                    && d.trilha().pontos().compareTo(new BigDecimal(c[8])) == 0
                    && txt(d.trilha().total()).equals(c[9]) && txt(d.trilha().mensal()).equals(c[10])
                    && String.valueOf(d.cabe()).equals(c[11]);
            if (!igual) diferencas.add(String.join(";", c));
        }

        assertThat(linhas).hasSize(686);
        assertThat(diferencas).as("diferenças em relação ao painel").isEmpty();
    }

    @Test
    void exemploDeSeiscentosMil() {
        // R$ 600 mil, 20% de entrada sem ato, 24 meses, comissão de 6%.
        Condicao c = CalculadoraDeCondicao.calcular(new BigDecimal("600000"), 24,
                new BigDecimal("20"), BigDecimal.ZERO, new BigDecimal("6")).orElseThrow();

        assertThat(c.base()).isEqualByComparingTo("663493.17");
        assertThat(c.entrada()).isEqualByComparingTo("132698.63");
        assertThat(c.gestao()).isEqualByComparingTo("663.49");
        assertThat(c.parcela()).isEqualByComparingTo("6192.59");
        assertThat(c.primeiraParcela()).isEqualByComparingTo("6192.82");
        assertThat(c.comissaoMensal()).isEqualByComparingTo("1658.73");
        assertThat(c.incorporadoraMensal()).isEqualByComparingTo("3870.37");
        assertThat(c.saldoFinanciar()).isEqualByComparingTo("530794.54");
    }

    @Test
    void emTodaParcelaIncorporadoraMaisComissaoMaisGestaoDaAParcela() throws Exception {
        for (String[] linha : ler("/conferencia/condicao.csv")) {
            Condicao c = calcular(linha);
            assertThat(c.incorporadoraMensal().add(c.comissaoMensal()).add(c.gestao()))
                    .as(String.join(";", linha))
                    .isEqualByComparingTo(c.parcela());
        }
    }

    @Test
    void gestaoTemPisoDe296() {
        Condicao barata = CalculadoraDeCondicao.calcular(new BigDecimal("150000"), 24,
                new BigDecimal("20"), BigDecimal.ZERO, null).orElseThrow();

        assertThat(barata.gestao()).isEqualByComparingTo("296.00");
        // Comissão nula = a padrão, 6%.
        assertThat(barata.percentualComissao()).isEqualByComparingTo("6");
    }

    @Test
    void semValorOuSemPrazoNaoHaCondicao() {
        assertThat(CalculadoraDeCondicao.calcular(null, 24, BigDecimal.TEN, BigDecimal.ZERO, null)).isEmpty();
        assertThat(CalculadoraDeCondicao.calcular(BigDecimal.ZERO, 24, BigDecimal.TEN, BigDecimal.ZERO, null)).isEmpty();
        assertThat(CalculadoraDeCondicao.calcular(new BigDecimal("-1"), 24, BigDecimal.TEN, BigDecimal.ZERO, null)).isEmpty();
        assertThat(CalculadoraDeCondicao.calcular(new BigDecimal("500000"), 0, BigDecimal.TEN, BigDecimal.ZERO, null)).isEmpty();
    }

    // ---------------------------------------------------------------- apoio

    private static Condicao calcular(String[] c) {
        return CalculadoraDeCondicao.calcular(new BigDecimal(c[0]), Integer.parseInt(c[3]),
                new BigDecimal(c[1]), new BigDecimal(c[2]), new BigDecimal(c[4])).orElseThrow();
    }

    private static String txt(BigDecimal valor) {
        return valor.toPlainString();
    }

    /** As linhas da tabela, sem o cabeçalho, já separadas por ";". */
    private static List<String[]> ler(String recurso) throws Exception {
        var entrada = Objects.requireNonNull(CalculadoraDeCondicaoTest.class.getResourceAsStream(recurso), recurso);
        try (var leitor = new BufferedReader(new InputStreamReader(entrada, StandardCharsets.UTF_8))) {
            return leitor.lines().skip(1).filter(l -> !l.isBlank()).map(l -> l.split(";")).toList();
        }
    }
}
