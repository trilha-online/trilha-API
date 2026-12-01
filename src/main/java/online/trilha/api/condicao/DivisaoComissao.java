package online.trilha.api.condicao;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * A comissão de uma condição dividida entre os corretores, em pontos do valor
 * final do imóvel. O que os corretores não levam fica com a Trilha.
 *
 * @param cabe falso quando os pontos dos corretores passam da comissão total
 */
public record DivisaoComissao(List<Parte> corretores, Parte trilha, boolean cabe) {

    /** Uma parte da comissão. Na parte da Trilha, corretorId é nulo. */
    public record Parte(UUID corretorId, BigDecimal pontos, BigDecimal total, BigDecimal mensal) {
    }

    /** O pedido de uma fatia: tantos pontos (3,6 = 3,6% do valor final) para tal corretor. */
    public record Fatia(UUID corretorId, BigDecimal pontos) {
    }
}
