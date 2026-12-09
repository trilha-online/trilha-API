package online.trilha.api.parceiro;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioRepository;
import online.trilha.api.parcela.PagamentoService;
import online.trilha.api.parcela.Parcela;
import online.trilha.api.proposta.Proposta;
import online.trilha.api.repasse.Repasse;
import online.trilha.api.repasse.RepasseRepository;
import online.trilha.api.repasse.RepasseStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A visão consolidada do corretor P. Ele tem três negócios: um na trilha há 7
 * meses e alguns dias (com X dividindo a comissão), um que foi cancelado já na
 * trilha e um ainda em fechamento, que não entra.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ComissaoDoCorretorIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;
    @Autowired
    private NegocioRepository negocios;
    @Autowired
    private RepasseRepository repasses;

    private String tokenAdmin, tokenP, tokenX, tokenVendedor;
    private Parceiro p, x;
    private Negocio naTrilha, cancelado, emFechamento;
    private String compradorNaTrilha;

    @BeforeAll
    void montarCenario() {
        Conta vendedor = cenario.conta(ContaTipo.incorporadora);
        Conta contaP = cenario.conta(ContaTipo.parceiro);
        Conta contaX = cenario.conta(ContaTipo.parceiro);
        Incorporadora inc = cenario.incorporadora(vendedor);
        p = cenario.corretor(contaP, null);
        x = cenario.corretor(contaX, null);
        Empreendimento e = cenario.empreendimento(inc, true);

        // Na trilha há 7 meses e alguns dias: mês 8 de 24.
        Proposta prop = cenario.proposta(cenario.imovel(e, ImovelStatus.em_trilha), p);
        cenario.comissao(prop, p, true, new BigDecimal("300.00"));
        cenario.comissao(prop, x, false, new BigDecimal("150.00"));
        compradorNaTrilha = prop.getComprador().getNome();
        naTrilha = cenario.emTrilha(cenario.negocio(prop));
        naTrilha.setJornadaInicio(OffsetDateTime.now().minusMonths(7).minusDays(3));
        naTrilha = negocios.saveAndFlush(naTrilha);
        Parcela p1 = cenario.parcela(naTrilha, 1, true);
        Parcela p2 = cenario.parcela(naTrilha, 2, true);
        Parcela p3 = cenario.parcela(naTrilha, 3, false);
        cenario.repasse(p1, p, "300.00", RepasseStatus.concluido);
        Repasse antigo = cenario.repasse(p2, p, "300.00", RepasseStatus.cancelado);
        antigo.setErro(PagamentoService.REPASSADO_NO_ANTIGO);
        repasses.saveAndFlush(antigo);
        cenario.repasse(p3, p, "300.00", RepasseStatus.aguardando_pagamento);
        cenario.repasse(p1, x, "150.00", RepasseStatus.concluido);

        // Cancelado já na trilha: recebeu uma, a outra foi cancelada junto com o negócio.
        Proposta prop2 = cenario.proposta(cenario.imovel(e, ImovelStatus.em_trilha), p);
        cenario.comissao(prop2, p, true, new BigDecimal("200.00"));
        cancelado = cenario.emTrilha(cenario.negocio(prop2));
        Parcela c1 = cenario.parcela(cancelado, 1, true);
        Parcela c2 = cenario.parcela(cancelado, 2, false);
        cenario.repasse(c1, p, "200.00", RepasseStatus.concluido);
        cenario.repasse(c2, p, "200.00", RepasseStatus.cancelado);
        cancelado = cenario.cancelar(cancelado, "Desistiu");

        Proposta prop3 = cenario.proposta(cenario.imovel(e, ImovelStatus.em_negociacao), p);
        emFechamento = cenario.negocio(prop3);

        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
        tokenP = cenario.token(contaP);
        tokenX = cenario.token(contaX);
        tokenVendedor = cenario.token(vendedor);
    }

    @Test
    void oCorretorVeOsNegociosDaTrilhaComAComissaoDele() {
        ResponseEntity<String> r = getComToken("/api/v1/corretores/minha-comissao", tokenP);
        assertThat(r.getStatusCode().value()).as(r.getBody()).isEqualTo(200);
        String corpo = r.getBody();

        assertThat(corpo).contains(naTrilha.getId().toString(), cancelado.getId().toString())
                .doesNotContain(emFechamento.getId().toString());
        // Total: recebido 300 (Pix) + 300 (sistema antigo) + 200 (cancelado) = 800; a receber 300.
        assertThat(new BigDecimal(topo(corpo, "recebido"))).isEqualByComparingTo("800.00");
        assertThat(new BigDecimal(topo(corpo, "aReceber"))).isEqualByComparingTo("300.00");
        assertThat(new BigDecimal(topo(corpo, "total"))).isEqualByComparingTo("1100.00");

        String doNegocio = trecho(corpo, naTrilha);
        assertThat(doNegocio)
                .contains("\"mesDaTrilha\":8", "\"parcelasPagas\":2", "\"prazoMeses\":24")
                .contains("\"precoInicial\":600000.00", "\"precoReajustado\":663493.17")
                .contains("\"principal\":true", "\"valorMensal\":300.00")
                .contains("\"recebido\":600.00", "\"aReceber\":300.00", "\"total\":900.00")
                .contains("\"valorParcela\":6192.60", "\"vendedor\":5500.00", "\"corretores\":450.00", "\"trilha\":242.60")
                .contains(compradorNaTrilha);
        assertThat(corpo).doesNotContain("\"cpf\"", "\"email\"", "\"telefone\"");

        String doCancelado = trecho(corpo, cancelado);
        assertThat(doCancelado).contains("\"status\":\"cancelado\"", "\"mesDaTrilha\":1",
                "\"recebido\":200.00", "\"aReceber\":0");
    }

    @Test
    void oOutroCorretorSoVeOQueEDele() {
        String corpo = getComToken("/api/v1/corretores/minha-comissao", tokenX).getBody();
        assertThat(corpo).contains(naTrilha.getId().toString()).doesNotContain(cancelado.getId().toString());
        assertThat(new BigDecimal(topo(corpo, "recebido"))).isEqualByComparingTo("150.00");
        assertThat(trecho(corpo, naTrilha)).contains("\"principal\":false", "\"valorMensal\":150.00");
    }

    @Test
    void aTrilhaAbreADeQualquerCorretorEOsOutrosNao() {
        ResponseEntity<String> daTrilha = getComToken("/api/v1/corretores/" + p.getId() + "/comissao", tokenAdmin);
        assertThat(daTrilha.getStatusCode().value()).isEqualTo(200);
        assertThat(new BigDecimal(topo(daTrilha.getBody(), "total"))).isEqualByComparingTo("1100.00");

        assertThat(getComToken("/api/v1/corretores/" + p.getId() + "/comissao", tokenP).getStatusCode().value())
                .isEqualTo(200);
        assertThat(getComToken("/api/v1/corretores/" + p.getId() + "/comissao", tokenX).getStatusCode().value())
                .isEqualTo(404);
        assertThat(getComToken("/api/v1/corretores/" + p.getId() + "/comissao", tokenVendedor).getStatusCode().value())
                .isEqualTo(403);
        assertThat(getComToken("/api/v1/corretores/minha-comissao", tokenVendedor).getStatusCode().value())
                .isEqualTo(403);
        assertThat(getComToken("/api/v1/corretores/minha-comissao", tokenAdmin).getStatusCode().value())
                .isEqualTo(403);
    }

    // ---------------------------------------------------------------- apoio

    /** O pedaço do JSON de um negócio: do id dele até o fim do objeto da visão geral. */
    private static String trecho(String corpo, Negocio n) {
        int inicio = corpo.indexOf("{\"negocioId\":\"" + n.getId());
        assertThat(inicio).as("o negócio está na lista").isGreaterThanOrEqualTo(0);
        int fim = corpo.indexOf("\"visaoGeral\"", inicio);
        return corpo.substring(inicio, corpo.indexOf('}', fim) + 1);
    }

    /** Um número do topo do JSON (antes da lista de negócios). */
    private static String topo(String corpo, String nome) {
        String topo = corpo.substring(0, corpo.indexOf("\"negocios\""));
        int i = topo.indexOf("\"" + nome + "\":") + nome.length() + 3;
        int f = i;
        while (f < topo.length() && "0123456789.-".indexOf(topo.charAt(f)) >= 0) f++;
        return topo.substring(i, f);
    }
}
