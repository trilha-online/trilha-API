package online.trilha.api.proposta;

import online.trilha.api.condicao.Condicao;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * O retrato da condição no dia da proposta, em JSON (coluna proposta.condicao),
 * com os mesmos nomes de campo do painel — as propostas migradas e as novas
 * ficam no mesmo formato. Ordem 0 = condição especial, sem opção cadastrada.
 */
final class CondicaoCongelada {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private CondicaoCongelada() {
    }

    static String json(int ordem, Condicao c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ordem", ordem);
        m.put("prazoMeses", c.prazoMeses());
        m.put("percentualEntrada", c.percentualEntrada());
        m.put("percentualAto", c.percentualAto());
        m.put("percentualComissao", c.percentualComissao());
        m.put("base", c.base());
        m.put("entrada", c.entrada());
        m.put("ato", c.ato());
        m.put("totalNaTrilha", c.totalNaTrilha());
        m.put("saldoFinanciar", c.saldoFinanciar());
        m.put("gestao", c.gestao());
        m.put("parcela", c.parcela());
        m.put("primeiraParcela", c.primeiraParcela());
        m.put("temSobra", c.temSobra());
        m.put("comissaoTotal", c.comissaoTotal());
        m.put("comissaoMensal", c.comissaoMensal());
        m.put("incorporadoraNaTrilha", c.incorporadoraNaTrilha());
        m.put("incorporadoraMensal", c.incorporadoraMensal());
        m.put("incorporadoraTotal", c.incorporadoraTotal());
        m.put("comissaoCabe", c.comissaoCabe());
        return JSON.writeValueAsString(m);
    }

    /** Os números da condição nas colunas da proposta (o que as telas e as contas leem). */
    static void preencher(Proposta p, Condicao c) {
        p.setPrazoMeses(c.prazoMeses());
        p.setPercentualAto(c.percentualAto());
        p.setPercentualEntrada(c.percentualEntrada());
        p.setPercentualComissao(c.percentualComissao());
        p.setValorBase(c.base());
        p.setValorAto(c.ato());
        p.setValorParcela(c.parcela());
        p.setValorEntrada(c.entrada());
        p.setValorSaldo(c.saldoFinanciar());
    }
}
