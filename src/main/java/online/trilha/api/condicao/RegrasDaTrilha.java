package online.trilha.api.condicao;

/**
 * Regras da jornada Trilha que valem para o sistema inteiro — as mesmas da
 * lib/trilha.ts do painel. Constantes da empresa, não campos de cadastro.
 */
public final class RegrasDaTrilha {

    /** Valorização do imóvel durante a trilha: 0,42% ao mês, compostos. */
    public static final double TAXA_REAJUSTE_MENSAL = 0.0042;

    /**
     * Gestão da Trilha, cobrada junto de cada parcela: 0,1% da base da própria
     * opção — então numa opção de 12 meses ela é menor do que numa de 36.
     */
    public static final double TAXA_GESTAO_MENSAL = 0.001;

    /**
     * Piso da gestão, em reais por mês. A gestão é o MAIOR entre R$ 296 e 0,1%
     * da base (o valor reajustado, não o preço de hoje — decisão de 26/out).
     */
    public static final double GESTAO_MINIMA_MENSAL = 296;

    /** Comissão dos corretores quando a incorporadora não define a dela: 6% do valor ajustado. */
    public static final double COMISSAO_PADRAO = 6;

    public static final int PRAZO_PADRAO_MESES = 24;

    /** Limites do "tempo de Trilha" definidos pela empresa. */
    public static final int PRAZO_TRILHA_MIN = 12;
    public static final int PRAZO_TRILHA_MAX = 36;

    /** Cada incorporadora define até quatro formatos de entrada parcelada. */
    public static final int MAX_OPCOES_PAGAMENTO = 4;

    private RegrasDaTrilha() {
    }
}
