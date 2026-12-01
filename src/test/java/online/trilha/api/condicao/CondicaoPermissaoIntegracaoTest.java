package online.trilha.api.condicao;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;


import static org.assertj.core.api.Assertions.assertThat;

/**
 * As condições de um imóvel pela API. Cenário:
 *
 *   Incorporadora A (comissão padrão de 6%), opção padrão: 20% de entrada, sem ato, 24 meses.
 *     Empreendimento A1 usa o padrão: imóvel de R$ 600 mil e um imóvel sem valor.
 *     Empreendimento A2 tem opção própria de 36 meses: imóvel de R$ 600 mil.
 *   Incorporadora B, sem opção nenhuma: imóvel de R$ 600 mil.
 *   Corretor P vinculado à A; Parceiro Trilha X com proposta no imóvel de A1.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CondicaoPermissaoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA, tokenP, tokenX;
    private Empreendimento a1, a2, b1;
    private Imovel deA1, semValor, deA2, deB1;

    @BeforeAll
    void montarCenario() {
        Conta admin = cenario.conta(ContaTipo.trilha_admin);
        Conta vendedorA = cenario.conta(ContaTipo.incorporadora);
        Conta contaP = cenario.conta(ContaTipo.parceiro);
        Conta contaX = cenario.conta(ContaTipo.parceiro);

        Incorporadora incA = cenario.incorporadora(vendedorA);
        Incorporadora incB = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        cenario.opcao(incA, 1);
        cenario.corretor(contaP, incA);
        var x = cenario.corretor(contaX, null);

        a1 = cenario.empreendimento(incA, true);
        a2 = cenario.empreendimento(incA, true);
        b1 = cenario.empreendimento(incB, true);
        cenario.opcaoDoEmpreendimento(a2, 1, 36);

        deA1 = cenario.imovel(a1, ImovelStatus.disponivel);
        semValor = cenario.imovel(a1, ImovelStatus.disponivel, null);
        deA2 = cenario.imovel(a2, ImovelStatus.disponivel);
        deB1 = cenario.imovel(b1, ImovelStatus.disponivel);
        cenario.proposta(deA1, x);

        tokenAdmin = cenario.token(admin);
        tokenVendedorA = cenario.token(vendedorA);
        tokenP = cenario.token(contaP);
        tokenX = cenario.token(contaX);
    }

    @Test
    void vendedorVeAsCondicoesComADivisaoDaParcela() {
        String condicoes = ok(condicoes(a1, deA1, tokenVendedorA));

        // Os números do exemplo de R$ 600 mil, iguais aos do painel.
        assertThat(condicoes).contains("\"situacao\":\"ok\"", "\"origem\":\"incorporadora\"",
                "\"parcela\":6192.59", "\"primeiraParcela\":6192.82", "\"saldoFinanciar\":530794.54",
                "\"incorporadoraMensal\":3870.37", "\"gestao\":663.49", "\"mensal\":1658.73");
    }

    @Test
    void corretorVeOQueFalaComOCompradorEAComissaoSemADivisao() {
        String condicoes = ok(condicoes(a1, deA1, tokenP));

        assertThat(condicoes).contains("\"parcela\":6192.59", "\"mensal\":1658.73", "\"total\":39809.59");
        assertThat(condicoes).doesNotContain("\"divisao\"", "3870.37", "663.49");
    }

    @Test
    void opcoesDoEmpreendimentoSubstituemOPadraoInteiro() {
        String condicoes = ok(condicoes(a2, deA2, tokenAdmin));

        assertThat(condicoes).contains("\"origem\":\"empreendimento\"", "\"prazoMeses\":36");
        assertThat(condicoes).doesNotContain("\"prazoMeses\":24");
    }

    @Test
    void incorporadoraSemOpcoesDaSemOpcoes() {
        assertThat(ok(condicoes(b1, deB1, tokenAdmin))).contains("\"situacao\":\"sem_opcoes\"", "\"condicoes\":[]");
    }

    @Test
    void imovelSemValorDaSemValor() {
        assertThat(ok(condicoes(a1, semValor, tokenAdmin))).contains("\"situacao\":\"sem_valor\"");
    }

    @Test
    void parceiroTrilhaNaoVeAsOpcoesLogado() {
        // Ele enxerga o imóvel da proposta dele, mas as opções ele consulta pelo simulador.
        assertThat(ok(condicoes(a1, deA1, tokenX))).contains("\"situacao\":\"sem_opcoes\"");
    }

    @Test
    void imovelForaDoRecorteDa404() {
        assertThat(condicoes(b1, deB1, tokenP).getStatusCode().value()).isEqualTo(404);
        // Imóvel de outro empreendimento no caminho errado também.
        assertThat(condicoes(a1, deA2, tokenAdmin).getStatusCode().value()).isEqualTo(404);
    }

    // ---------------------------------------------------------------- apoio

    private ResponseEntity<String> condicoes(Empreendimento e, Imovel i, String token) {
        return getComToken("/api/v1/empreendimentos/" + e.getId() + "/imoveis/" + i.getId() + "/condicoes", token);
    }

    private static String ok(ResponseEntity<String> resposta) {
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }
}
