package online.trilha.api.parcela;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Para quem vai cada parcela — a conta da função ratear_parcela do painel, em
 * centavos, como lá. Sem banco: recebe os números e devolve a divisão.
 *
 * Parcela mensal: a gestão vai para a Trilha; a comissão do mês vai para os
 * corretores (pela divisão congelada da proposta, ou inteira para o principal
 * quando não há divisão; venda direta = a comissão fica com a Trilha); o resto
 * é do vendedor. A sobra da divisão da comissão (centavos que não dividem por
 * igual) vai na 1ª parcela.
 *
 * O ato (parcela 0) vai inteiro para o vendedor.
 *
 * Quando a conta não fecha, a parcela fica sem divisão (ninguém recebe nada dela
 * até alguém corrigir), como no painel. "Não fecha" = a parte do vendedor ou a
 * da Trilha ficaria negativa.
 *
 * DIFERENÇA DO PAINEL (decidida em 07/dez): o painel também recusava a parcela
 * quando os corretores somavam mais que a comissão do mês. Com a comissão
 * dividida entre dois ou mais corretores, isso acontece sempre na 1ª parcela
 * quando o arredondamento perde centavos: a parte mensal de cada corretor é
 * arredondada para baixo, o centavo que sobra fica com a Trilha nos meses 2 em
 * diante, e na 1ª cada corretor recebe a sobra dele — que inclui esses
 * centavos. No negócio inteiro tudo fecha; só muda de mês. O painel deixava a
 * 1ª parcela sem divisão (nem vendedor nem corretores recebiam). Aqui a Trilha
 * cobre a diferença na 1ª com a parte dela (a gestão), e cada um recebe
 * exatamente o que a proposta congelou.
 */
public final class RateioDaParcela {

    private RateioDaParcela() {
    }

    /** A parte de um corretor na divisão congelada da proposta, em centavos. */
    public record Fatia(UUID corretor, long mensal, long total) {
    }

    /** A divisão, em centavos. corretores = soma de porCorretor. */
    public record Divisao(long vendedor, long corretores, long trilha, Map<UUID, Long> porCorretor) {
    }

    public static Divisao doAto(long valor) {
        return new Divisao(valor, 0, 0, Map.of());
    }

    /**
     * @param principal o corretor principal; nulo = venda direta da Trilha
     * @param divisao   a divisão congelada; vazia = o principal leva a comissão inteira
     */
    public static Optional<Divisao> mensal(long valor, int numero, int prazo, long gestao, long comissaoMensal,
                                           long comissaoTotal, List<Fatia> divisao, UUID principal) {
        long comissao = comissaoMensal + (numero == 1 ? comissaoTotal - comissaoMensal * prazo : 0);
        long vendedor = valor - gestao - comissao;
        if (vendedor < 0 || comissao < 0) return Optional.empty();

        Map<UUID, Long> porCorretor = new LinkedHashMap<>();
        long corretores = 0;
        if (!divisao.isEmpty()) {
            for (Fatia f : divisao) {
                long parte = f.mensal() + (numero == 1 ? f.total() - f.mensal() * prazo : 0);
                porCorretor.put(f.corretor(), parte);
                corretores += parte;
            }
        } else if (principal != null && comissao > 0) {
            porCorretor.put(principal, comissao);
            corretores = comissao;
        }
        long trilha = valor - vendedor - corretores;
        if (trilha < 0) return Optional.empty();

        return Optional.of(new Divisao(vendedor, corretores, trilha, porCorretor));
    }
}
