package online.trilha.api.simulador;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraTipo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * O simulador público, sem login. Só entra o que está de fato à venda:
 *
 *   A1 (incorporadora A, com opção padrão): imóvel de R$ 600 mil disponível,
 *      um em negociação e um sem valor.                          → simulável
 *   A2 (incorporadora A): só imóvel em negociação.               → fora (sem estoque)
 *   A3 (incorporadora A): empreendimento desativado.             → fora
 *   B1 (incorporadora B, sem opção nenhuma).                     → fora
 *   C1 (incorporadora C, desativada).                            → fora
 *   PF1 (proprietário pessoa física).                            → fora (avulso nunca é público)
 *   D1 (incorporadora D, comissão de 30%): a condição não fecha. → simulável, sem condições
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SimuladorIntegracaoTest extends BaseIntegracaoTest {

    private static final String BASE = "/api/v1/simulador/empreendimentos";

    @Autowired
    private CenarioDeAcesso cenario;

    private Empreendimento a1, a2, a3, b1, c1, pf1, d1;
    private Imovel aVenda, emNegociacao, semValor, deD1;

    @BeforeAll
    void montarCenario() {
        Incorporadora incA = comOpcao(cenario.incorporadora(cenario.conta(ContaTipo.incorporadora)));
        Incorporadora incB = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        Incorporadora incC = comOpcao(cenario.incorporadora(cenario.conta(ContaTipo.incorporadora)));
        Incorporadora incPF = comOpcao(cenario.incorporadora(cenario.conta(ContaTipo.incorporadora)));
        Incorporadora incD = comOpcao(cenario.incorporadora(cenario.conta(ContaTipo.incorporadora)));
        incPF.setTipo(IncorporadoraTipo.proprietario_pf);
        cenario.salvar(incPF);
        incD.setPercentualComissao(new BigDecimal("30.00"));
        cenario.salvar(incD);

        a1 = cenario.empreendimento(incA, true);
        aVenda = cenario.imovel(a1, ImovelStatus.disponivel);
        emNegociacao = cenario.imovel(a1, ImovelStatus.em_negociacao);
        semValor = cenario.imovel(a1, ImovelStatus.disponivel, null);

        a2 = cenario.empreendimento(incA, true);
        cenario.imovel(a2, ImovelStatus.em_negociacao);
        a3 = cenario.empreendimento(incA, false);
        cenario.imovel(a3, ImovelStatus.disponivel);
        b1 = cenario.empreendimento(incB, true);
        cenario.imovel(b1, ImovelStatus.disponivel);
        c1 = cenario.empreendimento(incC, true);
        cenario.imovel(c1, ImovelStatus.disponivel);
        pf1 = cenario.empreendimento(incPF, true);
        cenario.imovel(pf1, ImovelStatus.disponivel);
        d1 = cenario.empreendimento(incD, true);
        deD1 = cenario.imovel(d1, ImovelStatus.disponivel);

        // Desativada depois de tudo montado: o cadastro existe, só não está no ar.
        cenario.desativar(incC);
    }

    private Incorporadora comOpcao(Incorporadora i) {
        cenario.opcao(i, 1);
        return i;
    }

    @Test
    void semLoginListaSoOsEmpreendimentosSimulaveis() {
        String lista = ok(get(BASE));

        assertThat(lista).contains(id(a1), id(d1));
        assertThat(lista).doesNotContain(id(a2), id(a3), id(b1), id(c1), id(pf1));
    }

    @Test
    void soAsUnidadesAVenda() {
        String unidades = ok(get(BASE + "/" + a1.getId() + "/unidades"));

        assertThat(unidades).contains(aVenda.getId().toString());
        assertThat(unidades).doesNotContain(emNegociacao.getId().toString(), semValor.getId().toString());
    }

    @Test
    void aSimulacaoMostraAsCondicoesSemComissaoNemDivisao() {
        String simulacao = ok(get(BASE + "/" + a1.getId() + "/unidades/" + aVenda.getId()));

        assertThat(simulacao).contains("\"parcela\":6192.59", "\"primeiraParcela\":6192.82",
                "\"saldoFinanciar\":530794.54", "\"valorFinal\":663493.17");
        assertThat(simulacao).doesNotContain("omissao", "1658.73", "3870.37", "663.49,", "gestao");
    }

    @Test
    void condicaoQueNaoFechaSomeDaSimulacao() {
        assertThat(ok(get(BASE + "/" + d1.getId() + "/unidades/" + deD1.getId()))).contains("\"condicoes\":[]");
    }

    @Test
    void oQueNaoEstaAVendaDa404() {
        assertThat(status(get(BASE + "/" + a3.getId() + "/unidades"))).isEqualTo(404);
        assertThat(status(get(BASE + "/" + pf1.getId() + "/unidades"))).isEqualTo(404);
        assertThat(status(get(BASE + "/" + a1.getId() + "/unidades/" + emNegociacao.getId()))).isEqualTo(404);
        assertThat(status(get(BASE + "/" + d1.getId() + "/unidades/" + aVenda.getId()))).isEqualTo(404);
    }

    @Test
    void oRestoDaApiContinuaFechado() {
        assertThat(status(get("/api/v1/empreendimentos"))).isEqualTo(401);
    }

    // ---------------------------------------------------------------- apoio

    private static String id(Empreendimento e) {
        return e.getId().toString();
    }

    private static String ok(ResponseEntity<String> resposta) {
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }

    private static int status(ResponseEntity<String> resposta) {
        return resposta.getStatusCode().value();
    }
}
