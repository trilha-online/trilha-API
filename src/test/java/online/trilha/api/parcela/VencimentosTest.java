package online.trilha.api.parcela;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** As datas das parcelas, com o dia de vencimento 10 da configuração. */
class VencimentosTest {

    @Test
    void semDataEscolhidaAPrimeiraVenceNoDia10DoMesSeguinte() {
        OffsetDateTime inicio = OffsetDateTime.of(2026, 12, 7, 15, 0, 0, 0, ZoneOffset.ofHours(-3));
        assertThat(Vencimentos.primeiroPadrao(inicio, 10)).isEqualTo(LocalDate.of(2027, 1, 10));
    }

    @Test
    void oMesContaNoHorarioDeBrasilia() {
        // 31/12 às 23h30 em Brasília já é 1º/01 em UTC: a trilha começou em dezembro.
        OffsetDateTime inicio = OffsetDateTime.of(2027, 1, 1, 2, 30, 0, 0, ZoneOffset.UTC);
        assertThat(Vencimentos.primeiroPadrao(inicio, 10)).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(Vencimentos.doAto(inicio)).isEqualTo(LocalDate.of(2026, 12, 31));
    }

    @Test
    void asOutrasParcelasVencemSempreNoDiaDaConfiguracao() {
        LocalDate primeiro = LocalDate.of(2026, 12, 20);
        assertThat(Vencimentos.daParcela(primeiro, 1, 10)).isEqualTo(primeiro);
        assertThat(Vencimentos.daParcela(primeiro, 2, 10)).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(Vencimentos.daParcela(primeiro, 24, 10)).isEqualTo(LocalDate.of(2028, 11, 10));
    }
}
