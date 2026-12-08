package online.trilha.api.parcela;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * As datas das parcelas — as funções primeiro_vencimento_padrao e
 * vencimento_da_parcela do painel. O "dia" é o dia de vencimento da
 * configuração financeira (1 a 28; hoje, 10).
 */
public final class Vencimentos {

    public static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    private Vencimentos() {
    }

    /** Sem data escolhida pela Trilha, a 1ª parcela vence no dia do mês seguinte ao início da trilha. */
    public static LocalDate primeiroPadrao(OffsetDateTime inicioDaTrilha, int dia) {
        LocalDate inicio = inicioDaTrilha.atZoneSameInstant(BRASILIA).toLocalDate();
        return inicio.withDayOfMonth(1).plusMonths(1).plusDays(dia - 1L);
    }

    /**
     * A 1ª parcela vence na data escolhida; as outras, sempre no dia da
     * configuração, um mês depois da outra, contando do mês da 1ª.
     */
    public static LocalDate daParcela(LocalDate primeiro, int numero, int dia) {
        if (numero == 1) return primeiro;
        return primeiro.withDayOfMonth(1).plusMonths(numero - 1L).plusDays(dia - 1L);
    }

    /** O ato vence, por padrão, no dia em que a trilha começa. */
    public static LocalDate doAto(OffsetDateTime inicioDaTrilha) {
        return inicioDaTrilha.atZoneSameInstant(BRASILIA).toLocalDate();
    }
}
