package online.trilha.api.importacao;

import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelStatus;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * O que vai acontecer se a importação for aplicada — a lib/importacao/plano.ts
 * do painel. Compara as linhas lidas com as unidades do empreendimento, pela
 * identificação (sem diferenciar maiúsculas nem espaços nas pontas).
 *
 * Regra única: a importação só toca em unidades DISPONÍVEIS. Qualquer outro
 * status significa que alguém está trabalhando naquela unidade, e um negócio
 * em andamento não pode ser alterado por causa de uma planilha.
 *
 *   linha sem unidade igual         → criar
 *   unidade igual, disponível       → atualizar
 *   unidade igual, outro status     → ignorar
 *   unidade disponível fora do arquivo (entre as linhas incluídas) → indisponibilizar
 */
public record PlanoDeImportacao(List<Item> itens, List<Imovel> desaparecidas, Resumo resumo) {

    /** existente: a unidade com a mesma identificação, quando há. */
    public record Item(ImportacaoLinha linha, LinhaAcao acao, Imovel existente) {
    }

    /** Contagem só das linhas incluídas. */
    public record Resumo(long criar, long atualizar, long ignorar, long indisponibilizar) {
    }

    public static PlanoDeImportacao calcular(List<ImportacaoLinha> linhas, List<Imovel> existentes) {
        Map<String, Imovel> porIdentificacao = existentes.stream()
                .collect(Collectors.toMap(i -> chave(i.getIdentificacao()), Function.identity(), (a, b) -> a));

        List<Item> itens = linhas.stream().map(linha -> {
            Imovel existente = porIdentificacao.get(chave(linha.getIdentificacao()));
            if (existente == null) return new Item(linha, LinhaAcao.criar, null);
            if (existente.getStatus() != ImovelStatus.disponivel) return new Item(linha, LinhaAcao.ignorar, existente);
            return new Item(linha, LinhaAcao.atualizar, existente);
        }).toList();

        Set<String> noArquivo = new HashSet<>();
        linhas.stream().filter(ImportacaoLinha::isIncluir).forEach(l -> noArquivo.add(chave(l.getIdentificacao())));
        List<Imovel> desaparecidas = existentes.stream()
                .filter(i -> i.getStatus() == ImovelStatus.disponivel && !noArquivo.contains(chave(i.getIdentificacao())))
                .toList();

        List<Item> incluidos = itens.stream().filter(i -> i.linha().isIncluir()).toList();
        Resumo resumo = new Resumo(
                incluidos.stream().filter(i -> i.acao() == LinhaAcao.criar).count(),
                incluidos.stream().filter(i -> i.acao() == LinhaAcao.atualizar).count(),
                incluidos.stream().filter(i -> i.acao() == LinhaAcao.ignorar).count(),
                desaparecidas.size());
        return new PlanoDeImportacao(itens, desaparecidas, resumo);
    }

    static String chave(String identificacao) {
        return identificacao == null ? "" : identificacao.trim().toLowerCase();
    }
}
