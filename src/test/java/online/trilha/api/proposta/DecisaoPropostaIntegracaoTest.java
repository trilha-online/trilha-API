package online.trilha.api.proposta;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.CenarioDeAcesso;
import online.trilha.api.checklist.ChecklistAtor;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraTipo;
import online.trilha.api.parceiro.Parceiro;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Aceitar e recusar proposta. A receita do checklist do teste tem: duas tarefas
 * comuns, uma só para proprietário PF e uma desativada.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DecisaoPropostaIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private CenarioDeAcesso cenario;

    private String tokenAdmin, tokenP;
    private Parceiro p;
    private Empreendimento a1, localPf;
    private final String sufixo = UUID.randomUUID().toString().substring(0, 6);

    @BeforeAll
    void montarCenario() {
        Conta contaP = cenario.conta(ContaTipo.parceiro);
        Incorporadora incA = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        Incorporadora pf = cenario.incorporadora(cenario.conta(ContaTipo.incorporadora));
        pf.setTipo(IncorporadoraTipo.proprietario_pf);
        pf = cenario.salvar(pf);
        p = cenario.corretor(contaP, incA);
        a1 = cenario.empreendimento(incA, true);
        localPf = cenario.empreendimento(pf, true);

        cenario.modelo("Documentos do comprador " + sufixo, ChecklistAtor.parceiro, null, true);
        cenario.modelo("Matricula atualizada " + sufixo, ChecklistAtor.incorporadora, null, true);
        cenario.modelo("Documentos pessoais do proprietario " + sufixo, ChecklistAtor.incorporadora,
                IncorporadoraTipo.proprietario_pf, true);
        cenario.modelo("Tarefa aposentada " + sufixo, ChecklistAtor.trilha, null, false);

        tokenAdmin = cenario.token(cenario.conta(ContaTipo.trilha_admin));
        tokenP = cenario.token(contaP);
    }

    @Test
    void aceitarAbreONegocioTiraAUnidadeDoEstoqueEInvalidaAsConcorrentes() {
        Imovel unidade = cenario.imovel(a1, ImovelStatus.disponivel);
        Proposta escolhida = cenario.proposta(unidade, p);
        Proposta concorrente = cenario.proposta(unidade, null);

        ResponseEntity<String> resposta = postComToken(aceitar(escolhida), "{\"motivo\": \"Documentacao ok\"}", tokenAdmin);
        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        String negocioId = campo(resposta.getBody(), "negocioId");

        assertThat(proposta(escolhida)).contains("\"status\":\"aceita\"", "Documentacao ok");
        assertThat(proposta(concorrente)).contains("\"status\":\"invalidada\"");
        assertThat(getComToken("/api/v1/empreendimentos/" + a1.getId() + "/imoveis", tokenAdmin).getBody())
                .contains("\"id\":\"" + unidade.getId() + "\"");
        assertThat(unidadeStatus(unidade)).isEqualTo("em_negociacao");

        String checklist = getComToken("/api/v1/negocios/" + negocioId + "/checklist", tokenAdmin).getBody();
        assertThat(checklist).contains("Documentos do comprador " + sufixo, "Matricula atualizada " + sufixo);
        assertThat(checklist).doesNotContain("proprietario " + sufixo, "aposentada " + sufixo);
        // A receita de verdade (V8, trazida do Supabase) entra junto.
        assertThat(checklist).contains("Contrato assinado por todos", "Liberar entrega de chaves");
    }

    @Test
    void naoAceitaDuasVezesNemUnidadeQueJaSaiu() {
        Imovel unidade = cenario.imovel(a1, ImovelStatus.disponivel);
        Proposta proposta = cenario.proposta(unidade, p);
        assertThat(postComToken(aceitar(proposta), null, tokenAdmin).getStatusCode().value()).isEqualTo(200);

        ResponseEntity<String> deNovo = postComToken(aceitar(proposta), null, tokenAdmin);
        assertThat(deNovo.getStatusCode().value()).isEqualTo(422);
        assertThat(deNovo.getBody()).contains("aceita");

        Proposta naUnidadeQueSaiu = cenario.proposta(cenario.imovel(a1, ImovelStatus.em_negociacao), p);
        ResponseEntity<String> semEstoque = postComToken(aceitar(naUnidadeQueSaiu), null, tokenAdmin);
        assertThat(semEstoque.getStatusCode().value()).isEqualTo(422);
        assertThat(semEstoque.getBody()).contains("mais dispon");
    }

    @Test
    void vendaDeProprietarioPfLevaAReceitaDele() {
        Proposta proposta = cenario.proposta(cenario.imovel(localPf, ImovelStatus.disponivel), p);
        String negocioId = campo(postComToken(aceitar(proposta), null, tokenAdmin).getBody(), "negocioId");

        assertThat(getComToken("/api/v1/negocios/" + negocioId + "/checklist", tokenAdmin).getBody())
                .contains("Documentos pessoais do proprietario " + sufixo, "Documentos do comprador " + sufixo);
    }

    @Test
    void recusarGuardaOMotivoESoUmaVez() {
        Proposta proposta = cenario.proposta(cenario.imovel(a1, ImovelStatus.disponivel), p);

        ResponseEntity<String> recusa = postComToken(recusar(proposta), "{\"motivo\": \"Renda insuficiente\"}", tokenAdmin);
        assertThat(recusa.getStatusCode().value()).isEqualTo(200);
        assertThat(recusa.getBody()).contains("\"status\":\"recusada\"", "Renda insuficiente");

        assertThat(postComToken(recusar(proposta), null, tokenAdmin).getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void soATrilhaDecideEPropostaInexistenteDa404() {
        Proposta proposta = cenario.proposta(cenario.imovel(a1, ImovelStatus.disponivel), p);

        assertThat(postComToken(aceitar(proposta), null, tokenP).getStatusCode().value()).isEqualTo(403);
        assertThat(postComToken(recusar(proposta), null, tokenP).getStatusCode().value()).isEqualTo(403);
        assertThat(postComToken("/api/v1/propostas/" + UUID.randomUUID() + "/aceitar", null, tokenAdmin)
                .getStatusCode().value()).isEqualTo(404);
    }

    // ---------------------------------------------------------------- apoio

    private static String aceitar(Proposta p) {
        return "/api/v1/propostas/" + p.getId() + "/aceitar";
    }

    private static String recusar(Proposta p) {
        return "/api/v1/propostas/" + p.getId() + "/recusar";
    }

    private String proposta(Proposta p) {
        return getComToken("/api/v1/propostas/" + p.getId(), tokenAdmin).getBody();
    }

    private String unidadeStatus(Imovel unidade) {
        String lista = getComToken("/api/v1/empreendimentos/" + a1.getId() + "/imoveis", tokenAdmin).getBody();
        var achado = java.util.regex.Pattern.compile("\"id\":\"" + unidade.getId() + "\"[^}]*\"status\":\"([a-z_]+)\"")
                .matcher(lista);
        assertThat(achado.find()).isTrue();
        return achado.group(1);
    }
}
