package online.trilha.api.checklist;

import online.trilha.api.negocio.PapelNoNegocio;
import org.junit.jupiter.api.Test;

import java.util.List;

import static online.trilha.api.checklist.ChecklistAtor.*;
import static online.trilha.api.checklist.ChecklistStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

/** As contas do fechamento, sem banco: as mesmas regras da lib/fechamento.ts do painel. */
class FechamentoTest {

    @Test
    void tarefaDispensadaSaiDoAndamentoEmVezDeContarComoFeita() {
        var tarefas = List.of(t("A", 1, trilha, concluido), t("B", 1, trilha, nao_se_aplica),
                t("C", 1, trilha, pendente), t("D", 1, trilha, pendente));

        // 1 feita de 3 que contam = 33%, e não 2 de 4 = 50%.
        assertThat(Fechamento.progresso(tarefas)).isEqualTo(33);
    }

    @Test
    void tudoDispensadoE100ENadaE0() {
        assertThat(Fechamento.progresso(List.of(t("A", 1, trilha, nao_se_aplica)))).isEqualTo(100);
        assertThat(Fechamento.progresso(List.of())).isZero();
    }

    @Test
    void aBolaEDeQuemTemTarefaNoNivelAbertoENaoNosSeguintes() {
        var tarefas = List.of(t("A", 1, trilha, concluido), t("B", 2, incorporadora, pendente),
                t("C", 2, incorporadora, reprovado), t("D", 3, parceiro, pendente));

        assertThat(Fechamento.nivelAberto(tarefas).getAsInt()).isEqualTo(2);
        assertThat(Fechamento.bolaCom(tarefas)).containsExactly(incorporadora);
    }

    @Test
    void reprovadaNaoFechaONivel() {
        var tarefas = List.of(t("A", 1, parceiro, reprovado), t("B", 2, trilha, pendente));

        assertThat(Fechamento.nivelAberto(tarefas).getAsInt()).isEqualTo(1);
        assertThat(Fechamento.bolaCom(tarefas)).containsExactly(parceiro);
    }

    @Test
    void comTudoFechadoNaoHaNivelAbertoNemBola() {
        var tarefas = List.of(t("A", 1, trilha, concluido), t("B", 2, parceiro, nao_se_aplica));

        assertThat(Fechamento.nivelAberto(tarefas)).isEmpty();
        assertThat(Fechamento.bolaCom(tarefas)).isEmpty();
    }

    @Test
    void etapasVemPorNivelEDepoisPorNome() {
        var tarefas = List.of(t("Contrato", 2, trilha, pendente), t("Imóvel", 1, incorporadora, pendente),
                t("Comprador", 1, parceiro, pendente));

        assertThat(Fechamento.etapas(tarefas)).extracting(Fechamento.Etapa::nome)
                .containsExactly("Comprador", "Imóvel", "Contrato");
    }

    @Test
    void documentosDoCompradorSoParaOPrincipalEOAdmin() {
        var doComprador = t("Documentos do comprador", 1, parceiro, concluido);

        assertThat(Fechamento.podeAbrirArquivos(doComprador, PapelNoNegocio.admin)).isTrue();
        assertThat(Fechamento.podeAbrirArquivos(doComprador, PapelNoNegocio.corretor_principal)).isTrue();
        assertThat(Fechamento.podeAbrirArquivos(doComprador, PapelNoNegocio.corretor)).isFalse();
        assertThat(Fechamento.podeAbrirArquivos(doComprador, PapelNoNegocio.vendedor)).isFalse();
    }

    @Test
    void documentosPessoaisDoVendedorSoParaEleEOAdmin() {
        var doVendedor = t(Fechamento.ETAPA_VENDEDOR, 1, incorporadora, concluido);

        assertThat(Fechamento.podeAbrirArquivos(doVendedor, PapelNoNegocio.vendedor)).isTrue();
        assertThat(Fechamento.podeAbrirArquivos(doVendedor, PapelNoNegocio.admin)).isTrue();
        assertThat(Fechamento.podeAbrirArquivos(doVendedor, PapelNoNegocio.corretor_principal)).isFalse();
    }

    private static ChecklistItem t(String etapa, int nivel, ChecklistAtor ator, ChecklistStatus status) {
        ChecklistItem t = new ChecklistItem();
        t.setEtapa(etapa);
        t.setEtapaOrdem(nivel);
        t.setOrdem(1);
        t.setTitulo(etapa);
        t.setAtor(ator);
        t.setTipo(ChecklistTipo.documento);
        t.setStatus(status);
        return t;
    }
}
