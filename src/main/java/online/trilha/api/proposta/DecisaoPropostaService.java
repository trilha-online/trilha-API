package online.trilha.api.proposta;

import online.trilha.api.checklist.ChecklistItem;
import online.trilha.api.checklist.ChecklistItemRepository;
import online.trilha.api.checklist.ChecklistModelo;
import online.trilha.api.checklist.ChecklistModeloRepository;
import online.trilha.api.conta.ContaRepository;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelRepository;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Aceitar e recusar proposta — as funções aceitar_proposta e recusar_proposta
 * do banco, que saíram para cá. Só a Trilha decide.
 *
 * Aceitar mexe em lugares que não podem ficar pela metade, então é uma
 * transação só, com a proposta e a unidade travadas: a proposta vira aceita,
 * a unidade sai do estoque (em negociação), as outras propostas abertas da
 * mesma unidade são invalidadas, o negócio nasce e o checklist é copiado da
 * receita (comum + a do tipo de vendedor).
 *
 * Os avisos às partes pelo WhatsApp entram no Sprint 7 e, como no painel,
 * nunca desfazem a decisão.
 */
@Service
@Transactional
public class DecisaoPropostaService {

    private static final Set<PropostaStatus> ABERTAS = EnumSet.of(PropostaStatus.enviada, PropostaStatus.em_analise);

    private final PropostaRepository propostas;
    private final ImovelRepository imoveis;
    private final NegocioRepository negocios;
    private final ChecklistModeloRepository receita;
    private final ChecklistItemRepository tarefas;
    private final ContaRepository contas;

    public DecisaoPropostaService(PropostaRepository propostas, ImovelRepository imoveis, NegocioRepository negocios,
                                  ChecklistModeloRepository receita, ChecklistItemRepository tarefas,
                                  ContaRepository contas) {
        this.propostas = propostas;
        this.imoveis = imoveis;
        this.negocios = negocios;
        this.receita = receita;
        this.tarefas = tarefas;
        this.contas = contas;
    }

    public record Aceita(UUID propostaId, UUID negocioId, int tarefas) {
    }

    public Aceita aceitar(RecorteDeAcesso recorte, UUID propostaId, String motivo) {
        exigirTrilha(recorte, "Só a Trilha aceita proposta.");
        Proposta p = travar(propostaId);
        if (!ABERTAS.contains(p.getStatus())) {
            throw new RegraDeNegocioException("Esta proposta está como " + p.getStatus() + ", não dá para aceitar.");
        }
        Imovel unidade = imoveis.travar(p.getImovel().getId()).orElseThrow();
        if (unidade.getStatus() != ImovelStatus.disponivel) {
            throw new RegraDeNegocioException("Esta unidade não está mais disponível.");
        }

        UUID conta = recorte.usuario().id();
        p.setStatus(PropostaStatus.aceita);
        p.setMotivoDecisao(texto(motivo));
        p.setDecididaEm(OffsetDateTime.now());
        p.setDecididaPor(contas.getReferenceById(conta));
        unidade.setStatus(ImovelStatus.em_negociacao);
        propostas.invalidarConcorrentes(unidade.getId(), p.getId(), conta);

        Negocio n = new Negocio();
        n.setProposta(p);
        n.setImovel(unidade);
        n.setEmpreendimento(p.getEmpreendimento());
        n.setIncorporadora(p.getIncorporadora());
        n.setParceiro(p.getParceiro());
        n.setComprador(p.getComprador());
        n = negocios.saveAndFlush(n);

        int copiadas = 0;
        for (ChecklistModelo m : receita.receitaPara(p.getIncorporadora().getTipo().name())) {
            ChecklistItem t = new ChecklistItem();
            t.setNegocio(n);
            t.setEtapa(m.getEtapa());
            t.setEtapaOrdem(m.getEtapaOrdem());
            t.setOrdem(m.getOrdem());
            t.setTitulo(m.getTitulo());
            t.setAtor(m.getAtor());
            t.setTipo(m.getTipo());
            t.setExigeValidade(m.isExigeValidade());
            t.setInterna(m.isInterna());
            t.setInstrucoes(m.getInstrucoes());
            t.setPedeConjuge(m.isPedeConjuge());
            tarefas.save(t);
            copiadas++;
        }
        tarefas.flush();
        return new Aceita(p.getId(), n.getId(), copiadas);
    }

    public PropostaDto recusar(RecorteDeAcesso recorte, UUID propostaId, String motivo) {
        exigirTrilha(recorte, "Só a Trilha recusa proposta.");
        Proposta p = travar(propostaId);
        if (!ABERTAS.contains(p.getStatus())) {
            throw new RegraDeNegocioException("Esta proposta já foi decidida (" + p.getStatus() + ").");
        }
        p.setStatus(PropostaStatus.recusada);
        p.setMotivoDecisao(texto(motivo));
        p.setDecididaEm(OffsetDateTime.now());
        p.setDecididaPor(contas.getReferenceById(recorte.usuario().id()));
        return new PropostaDto(propostas.saveAndFlush(p));
    }

    private Proposta travar(UUID id) {
        return propostas.travar(id).orElseThrow(() -> new RecursoNaoEncontradoException("Proposta não encontrada."));
    }

    private static void exigirTrilha(RecorteDeAcesso recorte, String mensagem) {
        if (!recorte.admin()) throw new SemPermissaoException(mensagem);
    }

    private static String texto(String t) {
        return t == null || t.isBlank() ? null : t.trim();
    }
}
