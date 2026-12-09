package online.trilha.api.chavepix;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.comum.ChavePixTipo;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraTipo;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.parcela.Vencimentos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static online.trilha.api.checklist.ChecklistAtor.trilha;
import static online.trilha.api.checklist.ChecklistStatus.pendente;
import static online.trilha.api.checklist.ChecklistTipo.confirmacao;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Troca de chave Pix pela ficha do vendedor (a única escrita de chave que a API
 * tem hoje; os cadastros vêm no Sprint 6b). Cada teste usa um proprietário PF
 * novo, com chave "antiga@pix.test" (e-mail) no cadastro.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TrocaDeChavePixIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;
    @Autowired
    private JdbcTemplate jdbc;

    private String tokenAdmin;
    private Parceiro p;

    @BeforeAll
    void montarCenario() {
        Conta contaP = cenario.conta(ContaTipo.parceiro);
        p = cenario.corretor(contaP, null);
        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
    }

    private record Pf(Incorporadora cadastro, String token, Negocio negocio) {
    }

    @Test
    void aTrilhaTrocaPelaFichaUmRegistroPorOrigemEUmAvisoParaCadaLado() {
        Pf pf = proprietario();

        ResponseEntity<String> salva = putComToken(rota(pf), ficha(" nova@pix.test "), tokenAdmin);
        assertThat(salva.getStatusCode().value()).as(salva.getBody()).isEqualTo(200);

        List<Map<String, Object>> trocas = trocas(pf);
        assertThat(trocas).extracting(t -> t.get("origem")).containsExactlyInAnyOrder("ficha_vendedor", "incorporadora");
        assertThat(trocas).allSatisfy(t -> {
            assertThat(t.get("chave_antiga")).isEqualTo("antiga@pix.test");
            assertThat(t.get("chave_nova")).isEqualTo("nova@pix.test");
            assertThat(t.get("alterado_por_papel")).isEqualTo("trilha");
            assertThat(t.get("dono_avisado_em")).isNotNull();
        });

        Map<String, Object> daTrilha = avisoDaTrilha(pf, "antiga@pix.test", "nova@pix.test");
        assertThat(daTrilha.get("gravidade")).isEqualTo("info");
        assertThat(daTrilha.get("link")).isEqualTo("/proprietarios/" + pf.cadastro().getId());
        assertThat((String) daTrilha.get("texto"))
                .startsWith("De antiga@pix.test para nova@pix.test.\nAlterada por ")
                .contains("(trilha) em ").endsWith("\nConfira antes do próximo repasse.");

        List<Map<String, Object>> doDono = avisosDoDono(pf);
        assertThat(doDono).hasSize(1);
        assertThat(doDono.get(0).get("titulo")).isEqualTo("Sua chave Pix foi alterada por a equipe da Trilha");
        assertThat(doDono.get(0).get("gravidade")).isEqualTo("atencao");
        assertThat((String) doDono.get(0).get("texto")).contains("Nova chave: no•••@pix.test.");
        assertThat(doDono.get(0).get("link")).isEqualTo("/perfil");

        // Salvar de novo com a mesma chave não é troca.
        putComToken(rota(pf), ficha("nova@pix.test"), tokenAdmin);
        assertThat(trocas(pf)).hasSize(2);
        assertThat(avisosDoDono(pf)).hasSize(1);
    }

    @Test
    void oProprioDonoTrocandoEInformacaoParaEleEAtencaoParaATrilha() {
        Pf pf = proprietario();

        assertThat(putComToken(rota(pf), ficha("52998224725"), pf.token()).getStatusCode().value()).isEqualTo(200);

        Map<String, Object> daTrilha = avisoDaTrilha(pf, "antiga@pix.test", "52998224725");
        assertThat(daTrilha.get("gravidade")).isEqualTo("atencao");
        assertThat((String) daTrilha.get("texto")).contains("(proprietário) em ");
        assertThat(trocas(pf)).allSatisfy(t -> assertThat(t.get("alterado_por_papel")).isEqualTo("incorporadora"));

        List<Map<String, Object>> doDono = avisosDoDono(pf);
        assertThat(doDono).hasSize(1);
        assertThat(doDono.get(0).get("titulo")).isEqualTo("Sua chave Pix foi alterada");
        assertThat(doDono.get(0).get("gravidade")).isEqualTo("info");
        assertThat((String) doDono.get(0).get("texto")).contains("Nova chave: •••4725.");
    }

    @Test
    void tirarAChaveAvisaQueOsRepassesNaoSaem() {
        Pf pf = proprietario();

        assertThat(putComToken(rota(pf), ficha("  "), tokenAdmin).getStatusCode().value()).isEqualTo(200);

        assertThat((String) avisoDaTrilha(pf, "antiga@pix.test", "").get("texto"))
                .startsWith("De antiga@pix.test para sem chave.");
        assertThat((String) avisosDoDono(pf).get(0).get("texto"))
                .contains("A chave foi removida: sem ela, os repasses não saem.");
    }

    // ---------------------------------------------------------------- apoio

    private Pf proprietario() {
        Conta conta = cenario.conta(ContaTipo.incorporadora);
        Incorporadora i = cenario.incorporadora(conta);
        i.setTipo(IncorporadoraTipo.proprietario_pf);
        i.setChavePix("antiga@pix.test");
        i.setChavePixTipo(ChavePixTipo.email);
        i = cenario.salvar(i);
        Negocio n = cenario.negocio(cenario.proposta(
                cenario.imovel(cenario.empreendimento(i, true), ImovelStatus.em_negociacao), p));
        cenario.tarefa(n, "Contrato", 2, "Contrato", trilha, confirmacao, false, pendente);
        return new Pf(i, cenario.token(conta), n);
    }

    private static String rota(Pf pf) {
        return "/api/v1/negocios/" + pf.negocio().getId() + "/ficha-vendedor";
    }

    private static String ficha(String chavePix) {
        return "{\"vendedor\": {\"nome\": \"Pedro Proprietario\", \"email\": \"pedro@trilha.test\", "
                + "\"telefone\": \"53988887777\", \"cpf\": \"" + cpf() + "\", \"estadoCivil\": \"solteiro\"}, "
                + "\"banco\": {\"chavePix\": \"" + chavePix + "\"}}";
    }

    private List<Map<String, Object>> trocas(Pf pf) {
        return jdbc.queryForList("select * from chave_pix_alteracao where incorporadora_id = ? order by created_at",
                pf.cadastro().getId());
    }

    private Map<String, Object> avisoDaTrilha(Pf pf, String antiga, String nova) {
        String chave = "pix:incorporadora:" + pf.cadastro().getId() + ":" + AvisosDeChavePix.md5(antiga + ">" + nova)
                + ":" + LocalDate.now(Vencimentos.BRASILIA);
        return jdbc.queryForMap("select * from aviso where chave = ? and incorporadora_id is null", chave);
    }

    private List<Map<String, Object>> avisosDoDono(Pf pf) {
        return jdbc.queryForList("select * from aviso where incorporadora_id = ? and tipo = 'chave_pix'",
                pf.cadastro().getId());
    }

    private static String cpf() {
        int[] d = new int[11];
        do {
            for (int i = 0; i < 9; i++) d[i] = ThreadLocalRandom.current().nextInt(10);
        } while (d[0] == d[1] && d[1] == d[2]);
        for (int k = 9; k <= 10; k++) {
            int soma = 0;
            for (int i = 0; i < k; i++) soma += d[i] * (k + 1 - i);
            int resto = (soma * 10) % 11;
            d[k] = resto == 10 ? 0 : resto;
        }
        StringBuilder s = new StringBuilder();
        for (int v : d) s.append(v);
        return s.toString();
    }
}
