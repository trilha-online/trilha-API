package online.trilha.api.empreendimento;

import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraRepository;
import online.trilha.api.incorporadora.IncorporadoraTipo;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.negocio.NegocioRepository;
import online.trilha.api.proposta.PropostaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Cadastro de empreendimentos — o app/actions/empreendimentos.ts do painel.
 * Quem altera: o admin e a própria incorporadora. Tirar do ar e devolver é só
 * do admin. Quem enxerga sem poder alterar recebe 403; quem não enxerga, 404.
 */
@Service
@Transactional
public class EmpreendimentoEscritaService {

    private final EmpreendimentoRepository empreendimentos;
    private final EmpreendimentoService leitura;
    private final IncorporadoraRepository incorporadoras;
    private final PropostaRepository propostas;
    private final NegocioRepository negocios;

    public EmpreendimentoEscritaService(EmpreendimentoRepository empreendimentos, EmpreendimentoService leitura,
                                        IncorporadoraRepository incorporadoras, PropostaRepository propostas,
                                        NegocioRepository negocios) {
        this.empreendimentos = empreendimentos;
        this.leitura = leitura;
        this.incorporadoras = incorporadoras;
        this.propostas = propostas;
        this.negocios = negocios;
    }

    /** O resultado da criação: novo = false quando um local do proprietário PF foi reaproveitado. */
    public record Criado(Empreendimento empreendimento, boolean novo) {
    }

    /**
     * O vendedor cria sempre para a própria incorporadora; o admin, para a que
     * informar. Vale também para o proprietário pessoa física (vendedor avulso):
     * para ele, o "empreendimento" é o local do imóvel — o condomínio, ou o
     * endereço se for casa. Se ele já tem um local com o mesmo nome, reaproveita:
     * dois apartamentos no mesmo prédio ficam juntos (regra do painel).
     */
    public Criado criar(RecorteDeAcesso recorte, EmpreendimentoFormDto dados) {
        UUID incorporadoraId;
        if (recorte.admin()) {
            if (dados.incorporadoraId() == null) {
                throw new RegraDeNegocioException("Informe a incorporadora do empreendimento.");
            }
            incorporadoraId = dados.incorporadoraId();
        } else {
            if (recorte.incorporadoraPropria() == null) {
                throw new SemPermissaoException("Você não tem permissão para cadastrar empreendimentos.");
            }
            if (dados.incorporadoraId() != null && !dados.incorporadoraId().equals(recorte.incorporadoraPropria())) {
                throw new SemPermissaoException("Você só pode cadastrar empreendimentos da sua incorporadora.");
            }
            incorporadoraId = recorte.incorporadoraPropria();
        }
        Incorporadora incorporadora = incorporadoras.findById(incorporadoraId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Incorporadora não encontrada."));

        if (incorporadora.getTipo() == IncorporadoraTipo.proprietario_pf) {
            var mesmoLocal = empreendimentos.doNomeNaIncorporadora(incorporadoraId, dados.nome().trim());
            if (mesmoLocal.isPresent()) return new Criado(mesmoLocal.get(), false);
        }

        Empreendimento e = new Empreendimento();
        e.setIncorporadora(incorporadora);
        e.setNome(dados.nome().trim());
        e.setEndereco(textoOuNulo(dados.endereco()));
        return new Criado(empreendimentos.saveAndFlush(e), true);
    }

    public Empreendimento editar(RecorteDeAcesso recorte, UUID id, EmpreendimentoFormDto dados) {
        Empreendimento e = paraAlterar(recorte, id);
        e.setNome(dados.nome().trim());
        e.setEndereco(textoOuNulo(dados.endereco()));
        return empreendimentos.saveAndFlush(e);
    }

    /**
     * Tirar do ar ou devolver — o caminho REVERSÍVEL, que resolve quase todos os
     * casos reais (parceria suspensa, estoque vendido por outro caminho). Some do
     * simulador, do corretor e do próprio vendedor; nada é apagado. Só o admin.
     */
    public Empreendimento definirAtivo(RecorteDeAcesso recorte, UUID id, boolean ativo) {
        Empreendimento e = leitura.buscar(recorte, id);
        if (!recorte.admin()) {
            throw new SemPermissaoException(
                    "Só um administrador da Trilha pode tirar um empreendimento do ar ou devolvê-lo.");
        }
        e.setAtivo(ativo);
        return empreendimentos.saveAndFlush(e);
    }

    /**
     * Excluir é só para cadastro feito errado: as unidades e as condições vão
     * junto, mas empreendimento que já teve proposta ou negócio não sai —
     * apagar levaria o histórico. Para esses, o caminho é tirar do ar.
     */
    public void excluir(RecorteDeAcesso recorte, UUID id) {
        Empreendimento e = paraAlterar(recorte, id);

        List<String> preso = new ArrayList<>();
        long nPropostas = propostas.countByEmpreendimento_Id(id);
        long nNegocios = negocios.countByEmpreendimento_Id(id);
        if (nPropostas > 0) preso.add(nPropostas == 1 ? "1 proposta" : nPropostas + " propostas");
        if (nNegocios > 0) preso.add(nNegocios == 1 ? "1 negócio" : nNegocios + " negócios");
        if (!preso.isEmpty()) {
            throw new RegraDeNegocioException("Não dá para excluir: este empreendimento já tem "
                    + String.join(" e ", preso) + ". Apagar levaria o histórico junto. "
                    + "Para tirá-lo do ar, marque as unidades como indisponíveis.");
        }
        empreendimentos.delete(e);
        empreendimentos.flush();
    }

    /** O empreendimento, se quem pede enxerga (404) e pode alterar (403). */
    private Empreendimento paraAlterar(RecorteDeAcesso recorte, UUID id) {
        Empreendimento e = leitura.buscar(recorte, id);
        if (!recorte.admin() && !e.getIncorporadora().getId().equals(recorte.incorporadoraPropria())) {
            throw new SemPermissaoException("Você só pode alterar empreendimentos da sua incorporadora.");
        }
        return e;
    }

    private static String textoOuNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
