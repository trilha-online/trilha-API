package online.trilha.api.parcela;

import online.trilha.api.configfinanceiro.ConfigFinanceiroRepository;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.proposta.Proposta;
import online.trilha.api.proposta.PropostaCorretor;
import online.trilha.api.proposta.PropostaCorretorRepository;
import online.trilha.api.repasse.Repasse;
import online.trilha.api.repasse.RepasseBeneficiario;
import online.trilha.api.repasse.RepasseRepository;
import online.trilha.api.repasse.RepasseStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Gera as parcelas quando a trilha começa — gerar_parcelas, gerar_ato e
 * ratear_parcela do painel (conferidos iguais à produção). Chamado pelo
 * AndamentoDoFechamento, com o negócio travado, na mesma transação.
 *
 *   - parcelas 1..prazo: a 1ª vence na data escolhida pela Trilha ou no dia do
 *     mês seguinte; a 1ª leva a "primeiraParcela" da condição (com a sobra),
 *     as outras o valor da parcela;
 *   - ato (parcela 0), se a proposta tem ato: vence no dia em que a trilha começa;
 *   - cada parcela já nasce dividida entre vendedor, corretores e Trilha, com os
 *     repasses criados (aguardando o pagamento).
 *
 * Pode ser chamado de novo sem duplicar nada: parcela que já existe não é
 * recriada, e parcela já dividida não é dividida de novo (o negócio que volta ao
 * fechamento e torna a fechar mantém as parcelas que tinha).
 */
@Component
public class GeradorDeParcelas {

    private static final Logger LOG = LoggerFactory.getLogger(GeradorDeParcelas.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ParcelaRepository parcelas;
    private final RepasseRepository repasses;
    private final PropostaCorretorRepository divisoes;
    private final ConfigFinanceiroRepository config;

    public GeradorDeParcelas(ParcelaRepository parcelas, RepasseRepository repasses,
                             PropostaCorretorRepository divisoes, ConfigFinanceiroRepository config) {
        this.parcelas = parcelas;
        this.repasses = repasses;
        this.divisoes = divisoes;
        this.config = config;
    }

    public void gerar(Negocio n) {
        if (n.getJornadaInicio() == null) return;
        int dia = diaDeVencimento();
        Proposta p = n.getProposta();
        JsonNode condicao = ler(p.getCondicao());

        LocalDate primeiro = n.getPrimeiroVencimento() != null ? n.getPrimeiroVencimento()
                : Vencimentos.primeiroPadrao(n.getJornadaInicio(), dia);
        if (n.getPrimeiroVencimento() == null) n.setPrimeiroVencimento(primeiro);

        Map<Integer, Parcela> existentes = parcelas.doNegocio(n.getId()).stream()
                .collect(Collectors.toMap(Parcela::getNumero, Function.identity()));

        int prazo = p.getPrazoMeses() == null ? 0 : p.getPrazoMeses();
        for (int numero = 1; numero <= prazo; numero++) {
            if (existentes.containsKey(numero)) continue;
            BigDecimal valor = numero == 1 ? Optional.ofNullable(numero(condicao, "primeiraParcela"))
                    .orElse(p.getValorParcela()) : p.getValorParcela();
            if (valor == null) continue;
            existentes.put(numero, nova(n, numero, Vencimentos.daParcela(primeiro, numero, dia), valor));
        }

        if (n.getAtoVencimento() == null) n.setAtoVencimento(Vencimentos.doAto(n.getJornadaInicio()));
        BigDecimal ato = p.getValorAto();
        if (ato != null && ato.signum() > 0 && !existentes.containsKey(0)) {
            existentes.put(0, nova(n, 0, n.getAtoVencimento(), ato));
        }
        parcelas.flush();

        List<RateioDaParcela.Fatia> divisao = divisoes.daProposta(p.getId()).stream()
                .map(GeradorDeParcelas::fatia).toList();
        UUID principal = p.getParceiro() == null ? null : p.getParceiro().getId();
        existentes.values().stream().sorted(Comparator.comparing(Parcela::getNumero))
                .forEach(parcela -> ratear(parcela, p, condicao, divisao, principal));
    }

    /** ratear_parcela: congela a divisão na parcela e cria os repasses. Parcela já dividida fica como está. */
    private void ratear(Parcela parcela, Proposta p, JsonNode condicao, List<RateioDaParcela.Fatia> divisao,
                        UUID principal) {
        if (parcela.getValorVendedor() != null) return;
        long valor = centavos(parcela.getValor());

        RateioDaParcela.Divisao d;
        if (parcela.getNumero() == 0) {
            d = RateioDaParcela.doAto(valor);
        } else {
            Optional<RateioDaParcela.Divisao> conta = RateioDaParcela.mensal(valor, parcela.getNumero(),
                    p.getPrazoMeses() == null ? 0 : p.getPrazoMeses(),
                    centavos(numero(condicao, "gestao")), centavos(numero(condicao, "comissaoMensal")),
                    centavos(numero(condicao, "comissaoTotal")), divisao, principal);
            if (conta.isEmpty()) {
                LOG.warn("Parcela {} do negócio {}: a divisão não fecha. Ficou sem divisão.",
                        parcela.getNumero(), parcela.getNegocio().getId());
                return;
            }
            d = conta.get();
        }

        boolean paga = parcela.getStatus() == ParcelaStatus.paga;
        d.porCorretor().forEach((corretor, parte) -> {
            Repasse r = repasse(parcela, RepasseBeneficiario.corretor, parte, paga);
            r.setParceiro(parceiroDe(p, corretor));
            repasses.save(r);
        });
        repasses.save(repasse(parcela, RepasseBeneficiario.vendedor, d.vendedor(), paga));

        parcela.setValorVendedor(reais(d.vendedor()));
        parcela.setValorCorretores(reais(d.corretores()));
        parcela.setValorTrilha(reais(d.trilha()));
    }

    // ------------------------------------------------------------------ apoio

    private int diaDeVencimento() {
        return config.findById(true).map(c -> c.getDiaVencimento()).orElse(10);
    }

    private Parcela nova(Negocio n, int numero, LocalDate vencimento, BigDecimal valor) {
        Parcela parcela = new Parcela();
        parcela.setNegocio(n);
        parcela.setNumero(numero);
        parcela.setVencimento(vencimento);
        parcela.setValor(valor);
        return parcelas.save(parcela);
    }

    private static Repasse repasse(Parcela parcela, RepasseBeneficiario quem, long centavos, boolean paga) {
        Repasse r = new Repasse();
        r.setParcela(parcela);
        r.setNegocio(parcela.getNegocio());
        r.setBeneficiario(quem);
        r.setValor(reais(centavos));
        r.setStatus(paga ? RepasseStatus.pronto : RepasseStatus.aguardando_pagamento);
        return r;
    }

    /** O corretor pela divisão (ou o principal); a entidade já está carregada na proposta ou na divisão. */
    private online.trilha.api.parceiro.Parceiro parceiroDe(Proposta p, UUID corretor) {
        if (p.getParceiro() != null && p.getParceiro().getId().equals(corretor)) return p.getParceiro();
        return divisoes.daProposta(p.getId()).stream().map(PropostaCorretor::getParceiro)
                .filter(x -> x.getId().equals(corretor)).findFirst().orElseThrow();
    }

    private static RateioDaParcela.Fatia fatia(PropostaCorretor d) {
        return new RateioDaParcela.Fatia(d.getParceiro().getId(), centavos(d.getValorMensal()), centavos(d.getValorTotal()));
    }

    private static JsonNode ler(String json) {
        try {
            return json == null || json.isBlank() ? JSON.createObjectNode() : JSON.readTree(json);
        } catch (RuntimeException e) {
            return JSON.createObjectNode();
        }
    }

    /** Um número da condição congelada; ausente ou nulo = null. Aceita número ou texto. */
    static BigDecimal numero(JsonNode condicao, String campo) {
        JsonNode v = condicao.get(campo);
        if (v == null || v.isNull()) return null;
        String texto = v.toString().replace("\"", "").trim();
        if (texto.isEmpty() || texto.equals("null")) return null;
        return new BigDecimal(texto);
    }

    /** round(valor * 100), como no banco. Nulo = 0. */
    static long centavos(BigDecimal valor) {
        return valor == null ? 0 : valor.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    static BigDecimal reais(long centavos) {
        return BigDecimal.valueOf(centavos, 2);
    }
}
