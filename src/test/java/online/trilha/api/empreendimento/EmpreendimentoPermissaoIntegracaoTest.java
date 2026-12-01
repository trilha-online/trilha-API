package online.trilha.api.empreendimento;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.proposta.Proposta;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Quem enxerga quais empreendimentos e imóveis — matriz-permissoes.md, linhas
 * "empreendimento" e "imovel". Cenário:
 *
 *   Incorporadora A (vendedor A): A1 ativo [disponível, reservado] · A2 inativo
 *   Incorporadora B:              B1 ativo [da proposta, outro]
 *   Corretor vinculado à A · Parceiro Trilha principal da proposta em B1 ·
 *   Parceiro Trilha que só divide a comissão dessa proposta · Admin
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EmpreendimentoPermissaoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenVendedorA, tokenCorretorDaA, tokenParceiroTrilha, tokenQueDivide;
    private Empreendimento a1, a2, b1;
    private Imovel a1Disponivel, a1Reservado, b1DaProposta, b1Outro;

    @BeforeAll
    void montarCenario() {
        Conta admin = cenario.conta(ContaTipo.trilha_admin);
        Conta vendedorA = cenario.conta(ContaTipo.incorporadora);
        Conta vendedorB = cenario.conta(ContaTipo.incorporadora);
        Conta corretorDaA = cenario.conta(ContaTipo.parceiro);
        Conta parceiroTrilha = cenario.conta(ContaTipo.parceiro);
        Conta queDivide = cenario.conta(ContaTipo.parceiro);

        Incorporadora incA = cenario.incorporadora(vendedorA);
        Incorporadora incB = cenario.incorporadora(vendedorB);
        cenario.corretor(corretorDaA, incA);
        Parceiro trilha = cenario.corretor(parceiroTrilha, null);
        Parceiro divide = cenario.corretor(queDivide, null);

        a1 = cenario.empreendimento(incA, true);
        a2 = cenario.empreendimento(incA, false);
        b1 = cenario.empreendimento(incB, true);
        a1Disponivel = cenario.imovel(a1, ImovelStatus.disponivel);
        a1Reservado = cenario.imovel(a1, ImovelStatus.reservado);
        b1DaProposta = cenario.imovel(b1, ImovelStatus.em_negociacao);
        b1Outro = cenario.imovel(b1, ImovelStatus.disponivel);

        Proposta proposta = cenario.proposta(b1DaProposta, trilha);
        cenario.divideComissao(proposta, divide);

        tokenAdmin = cenario.token(admin);
        tokenVendedorA = cenario.token(vendedorA);
        tokenCorretorDaA = cenario.token(corretorDaA);
        tokenParceiroTrilha = cenario.token(parceiroTrilha);
        tokenQueDivide = cenario.token(queDivide);
    }

    // ---------------------------------------------------------------- lista de empreendimentos

    @Test
    void adminVeTodos() {
        String lista = lista(tokenAdmin);

        assertThat(lista).contains(id(a1), id(a2), id(b1));
    }

    @Test
    void vendedorVeSoOsProprioAtivos() {
        String lista = lista(tokenVendedorA);

        assertThat(lista).contains(id(a1));
        assertThat(lista).doesNotContain(id(a2), id(b1));
    }

    @Test
    void corretorVinculadoVeOsAtivosDaIncorporadoraDele() {
        String lista = lista(tokenCorretorDaA);

        assertThat(lista).contains(id(a1));
        assertThat(lista).doesNotContain(id(a2), id(b1));
    }

    @Test
    void parceiroTrilhaVeSoOsDasPropostasEmQueParticipa() {
        String lista = lista(tokenParceiroTrilha);

        assertThat(lista).contains(id(b1));
        assertThat(lista).doesNotContain(id(a1), id(a2));
    }

    @Test
    void corretorQueSoDivideAComissaoTambemVe() {
        assertThat(lista(tokenQueDivide)).contains(id(b1));
    }

    // ---------------------------------------------------------------- imóveis

    @Test
    void vendedorVeTodosOsImoveisDosSeusEmpreendimentos() {
        String imoveis = imoveis(tokenVendedorA, a1);

        assertThat(imoveis).contains(a1Disponivel.getId().toString(), a1Reservado.getId().toString());
    }

    @Test
    void corretorVinculadoVeSoImoveisDisponiveis() {
        String imoveis = imoveis(tokenCorretorDaA, a1);

        assertThat(imoveis).contains(a1Disponivel.getId().toString());
        assertThat(imoveis).doesNotContain(a1Reservado.getId().toString());
    }

    @Test
    void parceiroTrilhaVeSoOImovelDaProposta() {
        String imoveis = imoveis(tokenParceiroTrilha, b1);

        assertThat(imoveis).contains(b1DaProposta.getId().toString());
        assertThat(imoveis).doesNotContain(b1Outro.getId().toString());
    }

    @Test
    void imovelTrazOValorReajustadoCalculadoPeloBanco() {
        assertThat(imoveis(tokenVendedorA, a1)).contains("663493.17");
    }

    // ---------------------------------------------------------------- fora do recorte

    @Test
    void empreendimentoDeOutraIncorporadoraEhNaoEncontrado() {
        assertThat(getComToken("/api/v1/empreendimentos/" + id(b1), tokenVendedorA).getStatusCode().value())
                .isEqualTo(404);
        assertThat(getComToken("/api/v1/empreendimentos/" + id(b1) + "/imoveis", tokenVendedorA)
                .getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void empreendimentoInativoNaoApareceNemParaODono() {
        assertThat(getComToken("/api/v1/empreendimentos/" + id(a2), tokenVendedorA).getStatusCode().value())
                .isEqualTo(404);
    }

    @Test
    void semLoginNaoEntra() {
        assertThat(get("/api/v1/empreendimentos").getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void incorporadoraDesativadaPerdeAVisaoNaHora() {
        Conta vendedor = cenario.conta(ContaTipo.incorporadora);
        Incorporadora inc = cenario.incorporadora(vendedor);
        Empreendimento proprio = cenario.empreendimento(inc, true);
        String token = cenario.token(vendedor);
        assertThat(lista(token)).contains(id(proprio));

        cenario.desativar(inc);

        assertThat(lista(token)).doesNotContain(id(proprio));
    }

    // ---------------------------------------------------------------- apoio

    private String lista(String token) {
        var resposta = getComToken("/api/v1/empreendimentos", token);
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }

    private String imoveis(String token, Empreendimento e) {
        var resposta = getComToken("/api/v1/empreendimentos/" + id(e) + "/imoveis", token);
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        return resposta.getBody();
    }

    private static String id(Empreendimento e) {
        return e.getId().toString();
    }
}
