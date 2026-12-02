package online.trilha.api.importacao;

import online.trilha.api.importacao.LeitorDeEstoque.UnidadeLida;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * O que a IA leu, normalizado para as colunas, e os alertas de cada linha —
 * as funções numero/texto/calcularAlertas do app/actions/importacao.ts.
 *
 * Os alertas não impedem nada: dizem onde olhar com atenção nas trinta linhas
 * da tela de conferência.
 */
final class NormalizacaoDaLeitura {

    private NormalizacaoDaLeitura() {
    }

    /**
     * Número vindo da IA: número de verdade, ou texto. Texto com vírgula é lido
     * no formato brasileiro ("566.600,00"); sem vírgula, como está ("566600.00").
     */
    static BigDecimal numero(Object v) {
        if (v == null) return null;
        if (v instanceof Number n) return new BigDecimal(n.toString());
        String s = v.toString().trim().replace("R$", "").replace(" ", "");
        if (s.isEmpty()) return null;
        if (s.contains(",")) s = s.replace(".", "").replace(",", ".");
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static Integer inteiro(Object v) {
        BigDecimal n = numero(v);
        return n == null ? null : n.setScale(0, RoundingMode.HALF_UP).intValue();
    }

    static String texto(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    static List<String> alertas(UnidadeLida u, List<UnidadeLida> todas) {
        List<String> alertas = new ArrayList<>();
        BigDecimal valor = numero(u.valor());
        BigDecimal area = numero(u.metrosQuadrados());

        if (texto(u.identificacao()) == null) alertas.add("sem identificação");
        if (valor == null) alertas.add("sem valor");
        else if (valor.compareTo(BigDecimal.valueOf(50_000)) < 0 || valor.compareTo(BigDecimal.valueOf(20_000_000)) > 0) {
            alertas.add("valor fora da faixa esperada");
        }
        if (area != null && (area.compareTo(BigDecimal.TEN) < 0 || area.compareTo(BigDecimal.valueOf(2000)) > 0)) {
            alertas.add("área fora da faixa esperada");
        }

        String id = minusculo(texto(u.identificacao()));
        if (id != null && todas.stream().filter(o -> id.equals(minusculo(texto(o.identificacao())))).count() > 1) {
            alertas.add("identificação repetida no arquivo");
        }

        // Unidades da mesma tipologia costumam ter a mesma área. Divergência
        // grande é um bom indício de leitura errada.
        String tipologia = minusculo(texto(u.tipologia()));
        if (tipologia != null && area != null) {
            List<BigDecimal> irmas = todas.stream()
                    .filter(o -> tipologia.equals(minusculo(texto(o.tipologia()))))
                    .map(o -> numero(o.metrosQuadrados()))
                    .filter(Objects::nonNull)
                    .toList();
            if (irmas.size() > 2) {
                double media = irmas.stream().mapToDouble(BigDecimal::doubleValue).average().orElse(0);
                if (media > 0 && Math.abs(area.doubleValue() - media) / media > 0.25) {
                    alertas.add("área destoa das outras da mesma tipologia");
                }
            }
        }
        return alertas;
    }

    private static String minusculo(String s) {
        return s == null ? null : s.toLowerCase();
    }
}
