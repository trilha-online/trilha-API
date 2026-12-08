package online.trilha.api.parcela;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A divisão de cada parcela, em centavos, com contas feitas à mão. Exemplo:
 * parcela de R$ 1.000,00 em 24 meses, gestão de R$ 100,00, comissão de
 * R$ 150,00 por mês e R$ 3.600,07 no total — os 7 centavos que sobram vão na 1ª.
 */
class RateioDaParcelaTest {

    private static final UUID P = UUID.randomUUID();
    private static final UUID X = UUID.randomUUID();

    @Test
    void oPrincipalLevaAComissaoInteiraEASobraVaiNaPrimeira() {
        var primeira = RateioDaParcela.mensal(100000, 1, 24, 10000, 15000, 360007, List.of(), P).orElseThrow();
        assertThat(primeira.porCorretor()).containsEntry(P, 15007L);
        assertThat(primeira.vendedor()).isEqualTo(74993);
        assertThat(primeira.trilha()).isEqualTo(10000);

        var segunda = RateioDaParcela.mensal(100000, 2, 24, 10000, 15000, 360007, List.of(), P).orElseThrow();
        assertThat(segunda.porCorretor()).containsEntry(P, 15000L);
        assertThat(segunda.vendedor()).isEqualTo(75000);
    }

    @Test
    void comDivisaoCadaCorretorLevaASuaParteComASobraDele() {
        var divisao = List.of(new RateioDaParcela.Fatia(P, 9000, 216004), new RateioDaParcela.Fatia(X, 6000, 144003));

        var primeira = RateioDaParcela.mensal(100000, 1, 24, 10000, 15000, 360007, divisao, P).orElseThrow();
        assertThat(primeira.porCorretor()).containsEntry(P, 9004L).containsEntry(X, 6003L);
        assertThat(primeira.corretores()).isEqualTo(15007);
        assertThat(primeira.vendedor() + primeira.corretores() + primeira.trilha()).isEqualTo(100000);

        var terceira = RateioDaParcela.mensal(100000, 3, 24, 10000, 15000, 360007, divisao, P).orElseThrow();
        assertThat(terceira.porCorretor()).containsEntry(P, 9000L).containsEntry(X, 6000L);
    }

    @Test
    void vendaDiretaDeixaAComissaoComATrilha() {
        var d = RateioDaParcela.mensal(100000, 2, 24, 10000, 15000, 360007, List.of(), null).orElseThrow();
        assertThat(d.corretores()).isZero();
        assertThat(d.porCorretor()).isEmpty();
        assertThat(d.trilha()).isEqualTo(25000);
        assertThat(d.vendedor()).isEqualTo(75000);
    }

    @Test
    void quandoAContaNaoFechaAParcelaFicaSemDivisao() {
        // Comissão e gestão maiores que a parcela: o vendedor ficaria negativo.
        assertThat(RateioDaParcela.mensal(10000, 2, 24, 10000, 15000, 360000, List.of(), P)).isEmpty();
        // Corretores somando mais que a comissão E a gestão: a Trilha ficaria negativa.
        var demais = List.of(new RateioDaParcela.Fatia(P, 15000, 360000), new RateioDaParcela.Fatia(X, 20000, 480000));
        assertThat(RateioDaParcela.mensal(100000, 2, 24, 10000, 15000, 360000, demais, P)).isEmpty();
    }

    /**
     * O caso real que a trava do painel recusava (decisão de 07/dez): R$ 550 mil
     * em 30 meses, comissão de R$ 37.421,44 dividida 60/40 entre P e X, números
     * tirados do próprio código do painel. A parte mensal de cada corretor é
     * arredondada para baixo (748,42 + 498,95 = 1.247,37 contra 1.247,38), e na
     * 1ª parcela cada um recebe a sobra dele: os corretores somam 29 centavos a
     * mais que a comissão da parcela. A Trilha cobre com a gestão.
     */
    @Test
    void naPrimeiraParcelaATrilhaCobreOsCentavosQueGuardaNosOutrosMeses() {
        var divisao = List.of(new RateioDaParcela.Fatia(P, 74842, 2245286), new RateioDaParcela.Fatia(X, 49895, 1496858));

        var primeira = RateioDaParcela.mensal(478184, 1, 30, 62369, 124738, 3742144, divisao, P).orElseThrow();
        assertThat(primeira.porCorretor()).containsEntry(P, 74868L).containsEntry(X, 49903L);
        assertThat(primeira.vendedor()).isEqualTo(291073);
        assertThat(primeira.corretores()).isEqualTo(124771);
        assertThat(primeira.trilha()).isEqualTo(62340);

        // Da 2ª em diante, o centavo que a divisão não alcança fica com a Trilha.
        var segunda = RateioDaParcela.mensal(478162, 2, 30, 62369, 124738, 3742144, divisao, P).orElseThrow();
        assertThat(segunda.corretores()).isEqualTo(124737);
        assertThat(segunda.trilha()).isEqualTo(62370);
    }

    @Test
    void oAtoVaiInteiroParaOVendedor() {
        var ato = RateioDaParcela.doAto(3000000);
        assertThat(ato.vendedor()).isEqualTo(3000000);
        assertThat(ato.corretores() + ato.trilha()).isZero();
    }
}
