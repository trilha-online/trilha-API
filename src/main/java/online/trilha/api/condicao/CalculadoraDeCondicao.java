package online.trilha.api.condicao;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static online.trilha.api.condicao.RegrasDaTrilha.*;

/**
 * A conta de uma condição de pagamento e de como o dinheiro se divide — a
 * mesma da lib/pagamento.ts do painel (calcularCondicao e dividirComissao),
 * conferida centavo por centavo contra ela (ver CalculadoraDeCondicaoTest).
 *
 * POR QUE double E NÃO BigDecimal NO MEIO DA CONTA: o painel faz a conta em
 * número de ponto flutuante do JavaScript (que é o double do Java) e
 * arredonda para centavos a cada passo. Para dar exatamente o mesmo centavo
 * do painel — inclusive nos casos de meio centavo —, a conta aqui repete os
 * mesmos passos, na mesma ordem, com o mesmo tipo. A potência usa
 * StrictMath.pow, que dá o mesmo resultado em qualquer máquina. Tudo que sai
 * daqui sai em BigDecimal com 2 casas.
 *
 * A base NÃO é a coluna imovel.valor_reajustado (fixa em 24 meses): como o
 * prazo é livre, cada opção valoriza o valor original pelo seu próprio tempo.
 */
public final class CalculadoraDeCondicao {

    private static final double TOLERANCIA = 1e-9;

    private CalculadoraDeCondicao() {
    }

    /**
     * A condição de um imóvel numa opção de pagamento. Vazio quando não há o
     * que calcular (imóvel sem valor, prazo inválido): quem chama mostra
     * "informe o valor do imóvel" em vez de uma condição de zeros.
     *
     * @param percentualComissao nulo = comissão padrão (6%)
     */
    public static Optional<Condicao> calcular(BigDecimal valorImovel, int prazoMeses,
                                              BigDecimal percentualEntrada, BigDecimal percentualAto,
                                              BigDecimal percentualComissao) {
        if (valorImovel == null || valorImovel.signum() <= 0 || prazoMeses <= 0) return Optional.empty();

        double valor = valorImovel.doubleValue();
        double pctEntrada = percentualEntrada.doubleValue();
        double pctAto = percentualAto.doubleValue();
        double pctComissao = percentualComissao == null ? COMISSAO_PADRAO : percentualComissao.doubleValue();

        double base = emReais(centavos(valor * StrictMath.pow(1 + TAXA_REAJUSTE_MENSAL, prazoMeses)));
        double entrada = emReais(centavos((base * pctEntrada) / 100));
        double ato = emReais(centavos((base * pctAto) / 100));
        double totalNaTrilha = emReais(centavos(entrada) - centavos(ato));
        long gestaoCents = Math.max(centavos(GESTAO_MINIMA_MENSAL), centavos(base * TAXA_GESTAO_MENSAL));

        // Dividir em centavos garante que a soma das parcelas dê exatamente o
        // total. A sobra da divisão vai na primeira parcela.
        long totalCents = centavos(totalNaTrilha);
        long parcelaCents = Math.floorDiv(totalCents, prazoMeses);
        long sobraCents = totalCents - parcelaCents * prazoMeses;

        // A comissão incide sobre o valor ajustado e sai do que há para
        // parcelar — o ato é todo da incorporadora. A sobra da divisão da
        // comissão acompanha a sobra da parcela, que vai toda na primeira.
        long comissaoCents = centavos((base * pctComissao) / 100);
        long comissaoMensalCents = Math.floorDiv(comissaoCents, prazoMeses);

        // A parte da incorporadora é derivada da parcela, não dividida de novo:
        // assim incorporadora + comissão fecha com a parcela em todo mês.
        long incorporadoraMensalCents = parcelaCents - comissaoMensalCents;

        return Optional.of(new Condicao(
                prazoMeses,
                percentualEntrada,
                percentualAto,
                BigDecimal.valueOf(pctComissao),
                reais(centavos(base)),
                reais(centavos(entrada)),
                reais(centavos(ato)),
                reais(totalCents),
                reais(centavos(base) - centavos(entrada)),
                reais(gestaoCents),
                reais(parcelaCents + gestaoCents),
                reais(parcelaCents + sobraCents + gestaoCents),
                sobraCents > 0,
                reais(comissaoCents),
                reais(comissaoMensalCents),
                reais(centavos(entrada) - comissaoCents),
                reais(incorporadoraMensalCents),
                reais(centavos(base) - comissaoCents),
                comissaoCents <= totalCents));
    }

    /**
     * Divide a comissão de uma condição entre corretores, em PONTOS DO VALOR
     * FINAL do imóvel. O que sobra é da Trilha, e é DERIVADO (comissão −
     * corretores), não calculado de novo: as partes sempre fecham com a
     * comissão total e, por mês, com a comissão mensal.
     */
    public static DivisaoComissao dividirComissao(Condicao c, List<DivisaoComissao.Fatia> fatias) {
        double base = c.base().doubleValue();
        double pctComissao = c.percentualComissao().doubleValue();
        long comissaoCents = centavos(c.comissaoTotal().doubleValue());
        long comissaoMensalCents = centavos(c.comissaoMensal().doubleValue());

        long[] totais = new long[fatias.size()];
        double somaPontos = 0;
        long soma = 0;
        for (int i = 0; i < fatias.size(); i++) {
            double pontos = fatias.get(i).pontos().doubleValue();
            totais[i] = centavos((base * pontos) / 100);
            somaPontos += pontos;
            soma += totais[i];
        }
        // Pontos que somam exatamente a comissão podem passar dela por 1 centavo
        // de arredondamento; esse centavo sai do último corretor, não da Trilha.
        if (totais.length > 0 && Math.abs(somaPontos - pctComissao) < TOLERANCIA && soma != comissaoCents) {
            totais[totais.length - 1] += comissaoCents - soma;
            soma = comissaoCents;
        }

        List<DivisaoComissao.Parte> corretores = new ArrayList<>();
        long somaMensal = 0;
        for (int i = 0; i < fatias.size(); i++) {
            long mensal = Math.floorDiv(totais[i], c.prazoMeses());
            somaMensal += mensal;
            corretores.add(new DivisaoComissao.Parte(fatias.get(i).corretorId(), fatias.get(i).pontos(),
                    reais(totais[i]), reais(mensal)));
        }

        var trilha = new DivisaoComissao.Parte(null,
                BigDecimal.valueOf(Math.round((pctComissao - somaPontos) * 100), 2),
                reais(comissaoCents - soma), reais(comissaoMensalCents - somaMensal));
        boolean cabe = somaPontos <= pctComissao + TOLERANCIA && soma <= comissaoCents;
        return new DivisaoComissao(List.copyOf(corretores), trilha, cabe);
    }

    // ---- centavos: os mesmos passos do painel

    private static long centavos(double valor) {
        return Math.round(valor * 100);
    }

    private static double emReais(long centavos) {
        return centavos / 100.0;
    }

    private static BigDecimal reais(long centavos) {
        return BigDecimal.valueOf(centavos, 2);
    }
}
