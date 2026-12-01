package online.trilha.api.imovel;

import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.empreendimento.EmpreendimentoService;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.negocio.NegocioRepository;
import online.trilha.api.proposta.PropostaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Cadastro de unidades — o app/actions/imoveis.ts do painel. Quem altera: o
 * admin e a própria incorporadora, inclusive o proprietário pessoa física.
 *
 * O STATUS segue o fluxo (decidido em 01/dez): "em negociação" e "em trilha"
 * são colocados e tirados pelo sistema (aceitar proposta, fim do fechamento,
 * cancelamento). À mão, o vendedor só usa disponível, reservado e
 * indisponível, e não mexe no status de uma unidade com negócio em andamento.
 * O admin pode tudo, para corrigir casos raros.
 */
@Service
@Transactional
public class ImovelEscritaService {

    private static final Set<ImovelStatus> DO_FLUXO = EnumSet.of(ImovelStatus.em_negociacao, ImovelStatus.em_trilha);

    private final ImovelRepository imoveis;
    private final EmpreendimentoService empreendimentos;
    private final PropostaRepository propostas;
    private final NegocioRepository negocios;

    public ImovelEscritaService(ImovelRepository imoveis, EmpreendimentoService empreendimentos,
                                PropostaRepository propostas, NegocioRepository negocios) {
        this.imoveis = imoveis;
        this.empreendimentos = empreendimentos;
        this.propostas = propostas;
        this.negocios = negocios;
    }

    public Imovel criar(RecorteDeAcesso recorte, UUID empreendimentoId, ImovelFormDto dados) {
        Empreendimento empreendimento = paraAlterar(recorte, empreendimentoId);
        ImovelStatus status = dados.status() == null ? ImovelStatus.disponivel : dados.status();
        if (!recorte.admin() && DO_FLUXO.contains(status)) {
            throw new RegraDeNegocioException(statusDoFluxo());
        }
        conferirIdentificacao(empreendimentoId, dados.identificacao(), null);

        Imovel i = new Imovel();
        i.setEmpreendimento(empreendimento);
        i.setStatus(status);
        preencher(i, dados);
        return imoveis.saveAndFlush(i);
    }

    public Imovel editar(RecorteDeAcesso recorte, UUID empreendimentoId, UUID imovelId, ImovelFormDto dados) {
        paraAlterar(recorte, empreendimentoId);
        Imovel i = doEmpreendimento(empreendimentoId, imovelId);

        ImovelStatus novo = dados.status() == null ? i.getStatus() : dados.status();
        if (!recorte.admin() && novo != i.getStatus()) {
            if (DO_FLUXO.contains(i.getStatus())) {
                throw new RegraDeNegocioException("Esta unidade tem negócio em andamento: o status dela muda "
                        + "pelo próprio fluxo (aceite, fechamento ou cancelamento), não à mão.");
            }
            if (DO_FLUXO.contains(novo)) throw new RegraDeNegocioException(statusDoFluxo());
        }
        conferirIdentificacao(empreendimentoId, dados.identificacao(), imovelId);

        i.setStatus(novo);
        preencher(i, dados);
        return imoveis.saveAndFlush(i);
    }

    /**
     * Excluir é só para cadastro feito errado. Unidade que já recebeu proposta
     * não sai — apagar levaria o histórico. Para tirá-la do ar: indisponível.
     */
    public void excluir(RecorteDeAcesso recorte, UUID empreendimentoId, UUID imovelId) {
        paraAlterar(recorte, empreendimentoId);
        Imovel i = doEmpreendimento(empreendimentoId, imovelId);

        List<String> preso = new ArrayList<>();
        long nPropostas = propostas.countByImovel_Id(imovelId);
        long nNegocios = negocios.countByImovel_Id(imovelId);
        if (nPropostas > 0) preso.add(nPropostas == 1 ? "1 proposta" : nPropostas + " propostas");
        if (nNegocios > 0) preso.add(nNegocios == 1 ? "1 negócio" : nNegocios + " negócios");
        if (!preso.isEmpty()) {
            throw new RegraDeNegocioException("Não dá para excluir: esta unidade já tem " + String.join(" e ", preso)
                    + ". Para tirá-la do ar, mude o status para indisponível.");
        }
        imoveis.delete(i);
        imoveis.flush();
    }

    /** O empreendimento, se quem pede enxerga (404) e pode alterar (403). */
    private Empreendimento paraAlterar(RecorteDeAcesso recorte, UUID empreendimentoId) {
        Empreendimento e = empreendimentos.buscar(recorte, empreendimentoId);
        if (!recorte.admin() && !e.getIncorporadora().getId().equals(recorte.incorporadoraPropria())) {
            throw new SemPermissaoException("Você só pode alterar unidades da sua incorporadora.");
        }
        return e;
    }

    private Imovel doEmpreendimento(UUID empreendimentoId, UUID imovelId) {
        return imoveis.findById(imovelId)
                .filter(i -> i.getEmpreendimento().getId().equals(empreendimentoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade não encontrada."));
    }

    private void conferirIdentificacao(UUID empreendimentoId, String identificacao, UUID imovelId) {
        if (imoveis.identificacaoEmUso(empreendimentoId, identificacao.trim(), imovelId)) {
            throw new RegraDeNegocioException(
                    "Já existe uma unidade com a identificação \"" + identificacao.trim() + "\" neste empreendimento.");
        }
    }

    private static String statusDoFluxo() {
        return "\"Em negociação\" e \"em trilha\" são colocados pelo próprio sistema. "
                + "À mão, use disponível, reservado ou indisponível.";
    }

    private static void preencher(Imovel i, ImovelFormDto d) {
        i.setIdentificacao(d.identificacao().trim());
        i.setTipo(d.tipo() == null ? ImovelTipo.apartamento : d.tipo());
        i.setValor(d.valor());
        i.setTipologia(texto(d.tipologia()));
        i.setMetrosQuadrados(d.metrosQuadrados());
        i.setAreaTotal(d.areaTotal());
        i.setAreaGarden(d.areaGarden());
        i.setPosicaoSolar(texto(d.posicaoSolar()));
        i.setNumQuartos(d.numQuartos());
        i.setNumSuites(d.numSuites());
        i.setNumBanheiros(d.numBanheiros());
        i.setNumVagas(d.numVagas());
        i.setNumeroMatricula(texto(d.numeroMatricula()));
        i.setMatriculaVaga(texto(d.matriculaVaga()));
        i.setSacada(Boolean.TRUE.equals(d.sacada()));
        i.setChurrasqueira(Boolean.TRUE.equals(d.churrasqueira()));
        i.setObservacao(texto(d.observacao()));
    }

    private static String texto(String t) {
        return t == null || t.isBlank() ? null : t.trim();
    }
}
