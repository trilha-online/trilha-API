package online.trilha.api.importacao;

import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelStatus;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** O plano da importação, sem banco: as mesmas regras da lib/importacao/plano.ts do painel. */
class PlanoDeImportacaoTest {

    @Test
    void criaAtualizaOuIgnoraPelaIdentificacaoSemDiferenciarMaiusculas() {
        var plano = PlanoDeImportacao.calcular(
                List.of(linha("apto 101", true), linha(" APTO 102 ", true), linha("Apto 104", true)),
                List.of(imovel("Apto 101", ImovelStatus.disponivel), imovel("Apto 102", ImovelStatus.em_negociacao)));

        assertThat(plano.itens()).extracting(PlanoDeImportacao.Item::acao)
                .containsExactly(LinhaAcao.atualizar, LinhaAcao.ignorar, LinhaAcao.criar);
    }

    @Test
    void soUnidadeDisponivelForaDoArquivoSaiDoEstoque() {
        var plano = PlanoDeImportacao.calcular(
                List.of(linha("Apto 101", true)),
                List.of(imovel("Apto 101", ImovelStatus.disponivel), imovel("Apto 103", ImovelStatus.disponivel),
                        imovel("Apto 105", ImovelStatus.em_trilha)));

        assertThat(plano.desaparecidas()).extracting(Imovel::getIdentificacao).containsExactly("Apto 103");
    }

    @Test
    void linhaDesmarcadaNaoContaComoPresenteNemEntraNoResumo() {
        var plano = PlanoDeImportacao.calcular(
                List.of(linha("Apto 101", false), linha("Apto 104", true)),
                List.of(imovel("Apto 101", ImovelStatus.disponivel)));

        assertThat(plano.desaparecidas()).extracting(Imovel::getIdentificacao).containsExactly("Apto 101");
        assertThat(plano.resumo()).isEqualTo(new PlanoDeImportacao.Resumo(1, 0, 0, 1));
    }

    private static ImportacaoLinha linha(String identificacao, boolean incluir) {
        ImportacaoLinha l = new ImportacaoLinha();
        l.setIdentificacao(identificacao);
        l.setIncluir(incluir);
        return l;
    }

    private static Imovel imovel(String identificacao, ImovelStatus status) {
        Imovel i = new Imovel();
        i.setIdentificacao(identificacao);
        i.setStatus(status);
        return i;
    }
}
