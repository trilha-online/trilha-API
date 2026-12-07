package online.trilha.api.checklist;

import online.trilha.api.negocio.PapelNoNegocio;

import java.text.Collator;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Stream;

/**
 * A leitura de um fechamento — a mesma da lib/fechamento.ts do painel. Tudo
 * aqui é conta sobre a lista de tarefas, nada consulta banco, para a tela do
 * admin, a da incorporadora e a página do comprador nunca discordarem.
 *
 * A regra que organiza o resto: etapaOrdem é NÍVEL DE LIBERAÇÃO, não posição
 * numa fila. Duas etapas dividem o mesmo número quando correm juntas. Um nível
 * só abre quando todos os anteriores fecharam.
 */
public final class Fechamento {

    /** A etapa com os documentos pessoais do vendedor pessoa física. */
    public static final String ETAPA_VENDEDOR = "Documentação do vendedor";

    /** A tarefa onde fica o contrato assinado por todas as partes (receita do checklist, V8). */
    public static final String CONTRATO_ASSINADO = "Contrato assinado por todos";

    private static final Collator PT_BR = Collator.getInstance(Locale.of("pt", "BR"));

    private Fechamento() {
    }

    /** Fechada é tarefa que não espera mais ninguém. Reprovada NÃO fecha nada. */
    public static boolean estaFechada(ChecklistItem t) {
        return t.getStatus() == ChecklistStatus.concluido || t.getStatus() == ChecklistStatus.nao_se_aplica;
    }

    /** Dispensada: não se aplica a este negócio. Fecha o nível, mas não entra no andamento. */
    public static boolean dispensada(ChecklistItem t) {
        return t.getStatus() == ChecklistStatus.nao_se_aplica;
    }

    /** O nível aberto agora: o menor que ainda tem tarefa por fazer. Vazio = o fechamento acabou. */
    public static OptionalInt nivelAberto(List<ChecklistItem> tarefas) {
        return tarefas.stream().filter(t -> !estaFechada(t)).mapToInt(ChecklistItem::getEtapaOrdem).min();
    }

    /**
     * Quanto já andou, de 0 a 100. A tarefa dispensada sai da conta inteira: um
     * negócio de 20 tarefas com uma dispensada é um negócio de 19.
     */
    public static int progresso(List<ChecklistItem> tarefas) {
        if (tarefas.isEmpty()) return 0;
        List<ChecklistItem> contam = tarefas.stream().filter(t -> !dispensada(t)).toList();
        if (contam.isEmpty()) return 100;
        long feitas = contam.stream().filter(Fechamento::estaFechada).count();
        return (int) Math.round(feitas * 100.0 / contam.size());
    }

    /**
     * De quem é a bola: quem tem tarefa por fazer no nível ABERTO. Quem deve algo
     * de um nível adiante não está atrasado, está esperando a vez.
     */
    public static List<ChecklistAtor> bolaCom(List<ChecklistItem> tarefas) {
        OptionalInt nivel = nivelAberto(tarefas);
        if (nivel.isEmpty()) return List.of();
        return tarefas.stream()
                .filter(t -> !estaFechada(t) && t.getEtapaOrdem() == nivel.getAsInt())
                .map(ChecklistItem::getAtor)
                .distinct()
                .toList();
    }

    /** Há quantos dias nada acontece: desde a última conclusão, ou desde o início do negócio. */
    public static long diasParado(List<ChecklistItem> tarefas, OffsetDateTime inicio, OffsetDateTime agora) {
        OffsetDateTime ultimo = Stream.concat(
                        tarefas.stream().map(ChecklistItem::getConcluidoEm).filter(Objects::nonNull),
                        Stream.of(inicio))
                .max(Comparator.naturalOrder())
                .orElse(inicio);
        return Math.max(0, Duration.between(ultimo, agora).toDays());
    }

    /** As etapas na ordem de nível e, dentro do nível, de nome; as tarefas na ordem delas. */
    public static List<Etapa> etapas(List<ChecklistItem> tarefas) {
        Map<String, Etapa> mapa = new LinkedHashMap<>();
        for (ChecklistItem t : tarefas) {
            mapa.computeIfAbsent(t.getEtapa(), nome -> new Etapa(nome, t.getEtapaOrdem(), new ArrayList<>()))
                    .tarefas().add(t);
        }
        mapa.values().forEach(e -> e.tarefas().sort(Comparator.comparingInt(ChecklistItem::getOrdem)));
        return mapa.values().stream()
                .sorted(Comparator.comparingInt(Etapa::nivel).thenComparing(Etapa::nome, PT_BR))
                .toList();
    }

    public record Etapa(String nome, int nivel, List<ChecklistItem> tarefas) {
    }

    /**
     * Se quem olha pode ABRIR os arquivos desta tarefa — a regra de arquivo da
     * matriz de permissões (a função pode_ler_arquivo_tarefa do Supabase):
     *
     *   admin                                    → tudo
     *   etapa "Documentação do vendedor"         → só o vendedor
     *   dono da tarefa (vendedor ou principal)   → as dele
     *   qualquer participante                    → as que não são internas nem do corretor
     *
     * Tarefa do corretor = documentos do comprador: só o principal e a Trilha.
     */
    public static boolean podeAbrirArquivos(ChecklistItem t, PapelNoNegocio papel) {
        return podeAbrirArquivos(t, papel, online.trilha.api.negocio.NegocioDetalheDto.Fase.fechamento);
    }

    /**
     * Na trilha, os corretores (principal ou não) só abrem o contrato assinado
     * por todos — decisões 3 e 4 da matriz (01/dez). No fechamento vale a regra acima.
     */
    public static boolean podeAbrirArquivos(ChecklistItem t, PapelNoNegocio papel,
                                            online.trilha.api.negocio.NegocioDetalheDto.Fase fase) {
        boolean corretor = papel == PapelNoNegocio.corretor || papel == PapelNoNegocio.corretor_principal;
        if (corretor && fase == online.trilha.api.negocio.NegocioDetalheDto.Fase.trilha) {
            return CONTRATO_ASSINADO.equals(t.getTitulo());
        }
        return regraDoFechamento(t, papel);
    }

    private static boolean regraDoFechamento(ChecklistItem t, PapelNoNegocio papel) {
        if (papel == PapelNoNegocio.admin) return true;
        if (ETAPA_VENDEDOR.equals(t.getEtapa())) return papel == PapelNoNegocio.vendedor;
        if (papel == PapelNoNegocio.vendedor && t.getAtor() == ChecklistAtor.incorporadora) return true;
        if (papel == PapelNoNegocio.corretor_principal && t.getAtor() == ChecklistAtor.parceiro) return true;
        return !t.isInterna() && t.getAtor() != ChecklistAtor.parceiro;
    }
}
