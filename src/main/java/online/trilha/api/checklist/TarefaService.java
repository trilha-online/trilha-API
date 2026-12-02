package online.trilha.api.checklist;

import online.trilha.api.conta.ContaRepository;
import online.trilha.api.ficha.FichaQualificacaoRepository;
import online.trilha.api.ficha.FichaVendedorRepository;
import online.trilha.api.imovel.ImovelRepository;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.negocio.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * As escritas do checklist — o fechamento.ts do painel mais os gatilhos do banco
 * que davam as regras de verdade (dispensa_e_da_trilha, tarefa_exige_evidencia,
 * negocio_seque_o_checklist) e as policies de escrita.
 *
 * Quem mexe em quê (as policies do painel):
 *   admin     qualquer tarefa;
 *   vendedor  as tarefas de ator "incorporadora" dos negócios dele;
 *   corretor  o PRINCIPAL, as de ator "parceiro", só no fechamento (na trilha o
 *             corretor só lê — decisão de 01/dez). Quem divide a comissão só acompanha.
 * Não enxerga o negócio = 404; enxerga mas a tarefa não é dele = 403.
 *
 * Negócio cancelado não tem mais checklist para mexer: 422. (No painel, a escrita
 * passava e não mudava nada.)
 *
 * Toda escrita trava o negócio primeiro, e no fim confere se o fechamento acabou:
 * tudo concluído ou dispensado = negócio em jornada e imóvel em trilha; uma tarefa
 * reaberta depois disso = volta para o fechamento, imóvel em negociação.
 *
 * Fica para outros sprints, de propósito: gerar as parcelas quando a trilha começa
 * (Sprint 6, gerar_parcelas) e os avisos de andamento por nível (Sprint 7).
 */
@Service
@Transactional
public class TarefaService {

    private static final String NAO_E_SUA = "Esta tarefa não é sua. Só quem é responsável por ela pode marcá-la.";

    private final NegocioService negocios;
    private final NegocioRepository negocioRepo;
    private final ChecklistItemRepository tarefas;
    private final ChecklistArquivoRepository arquivos;
    private final FichaQualificacaoRepository fichas;
    private final FichaVendedorRepository fichasVendedor;
    private final ImovelRepository imoveis;
    private final ContaRepository contas;

    public TarefaService(NegocioService negocios, NegocioRepository negocioRepo, ChecklistItemRepository tarefas,
                         ChecklistArquivoRepository arquivos, FichaQualificacaoRepository fichas,
                         FichaVendedorRepository fichasVendedor, ImovelRepository imoveis, ContaRepository contas) {
        this.negocios = negocios;
        this.negocioRepo = negocioRepo;
        this.tarefas = tarefas;
        this.arquivos = arquivos;
        this.fichas = fichas;
        this.fichasVendedor = fichasVendedor;
        this.imoveis = imoveis;
        this.contas = contas;
    }

    /** Marcar como feita. Vale para documento, confirmação e formulário. */
    public void concluir(RecorteDeAcesso recorte, UUID negocioId, UUID tarefaId, TarefaFormularios.Conclusao dados) {
        Alvo a = alvo(recorte, negocioId, tarefaId);
        ChecklistItem t = a.tarefa();
        if (t.getTipo() == ChecklistTipo.veredito) {
            throw new RegraDeNegocioException("Esta tarefa pede um resultado: registre se foi aprovada ou reprovada.");
        }
        semDispensa(t);
        TarefaFormularios.Conclusao d = dados == null ? TarefaFormularios.Conclusao.VAZIA : dados;
        mudarStatus(t, ChecklistStatus.concluido);
        t.setReferenciaExterna(texto(d.referenciaExterna()));
        t.setObservacao(texto(d.observacao()));
        t.setEmitidoEm(d.emitidoEm());
        t.setValidoAte(d.validoAte());
        carimbar(recorte, t);
        seguirOChecklist(a.negocio());
    }

    /**
     * O resultado. Aprovado fecha a tarefa; reprovado NÃO fecha — deixa a tarefa
     * marcada e o fechamento parado, de propósito: crédito reprovado é o fim do
     * negócio, e quem decide isso é o cancelamento.
     */
    public void registrarVeredito(RecorteDeAcesso recorte, UUID negocioId, UUID tarefaId,
                                  TarefaFormularios.Veredito dados) {
        Alvo a = alvo(recorte, negocioId, tarefaId);
        ChecklistItem t = a.tarefa();
        if (t.getTipo() != ChecklistTipo.veredito) {
            throw new RegraDeNegocioException("Esta tarefa não tem resultado de aprovado ou reprovado.");
        }
        semDispensa(t);
        mudarStatus(t, dados.aprovado() ? ChecklistStatus.concluido : ChecklistStatus.reprovado);
        t.setObservacao(texto(dados.observacao()));
        carimbar(recorte, t);
        seguirOChecklist(a.negocio());
    }

    /** "Não se aplica": só a Trilha, e só o que está pendente — dispensar algo feito seria apagar um fato. */
    public void dispensar(RecorteDeAcesso recorte, UUID negocioId, UUID tarefaId, TarefaFormularios.Dispensa dados) {
        Alvo a = alvo(recorte, negocioId, tarefaId);
        ChecklistItem t = a.tarefa();
        if (!recorte.admin()) {
            throw new SemPermissaoException("Só a Trilha pode marcar uma tarefa como \"não se aplica\".");
        }
        if (t.getStatus() != ChecklistStatus.pendente && t.getStatus() != ChecklistStatus.nao_se_aplica) {
            throw new RegraDeNegocioException(
                    "Só uma tarefa pendente pode ser dispensada. Desfaça \"" + t.getTitulo() + "\" antes.");
        }
        t.setStatus(ChecklistStatus.nao_se_aplica);
        t.setDispensaMotivo(dados.motivo().trim());
        carimbar(recorte, t);
        seguirOChecklist(a.negocio());
    }

    /** Desfazer: marcar errado acontece, e um checklist sem volta é um checklist em que ninguém marca. */
    public void reabrir(RecorteDeAcesso recorte, UUID negocioId, UUID tarefaId) {
        Alvo a = alvo(recorte, negocioId, tarefaId);
        ChecklistItem t = a.tarefa();
        mudarStatus(t, ChecklistStatus.pendente);
        t.setDispensaMotivo(null);
        t.setConcluidoPor(null);
        t.setConcluidoEm(null);
        seguirOChecklist(a.negocio());
    }

    /** Ao anexar, a validade é uma estimativa de 30 dias; quem tem o papel na mão sabe a data real. */
    public void definirValidade(RecorteDeAcesso recorte, UUID negocioId, UUID tarefaId,
                                TarefaFormularios.Validade dados) {
        alvo(recorte, negocioId, tarefaId).tarefa().setValidoAte(dados.validoAte());
    }

    public void salvarReferencia(RecorteDeAcesso recorte, UUID negocioId, UUID tarefaId,
                                 TarefaFormularios.Referencia dados) {
        alvo(recorte, negocioId, tarefaId).tarefa().setReferenciaExterna(texto(dados.referencia()));
    }

    // ------------------------------------------------------------------ regras

    private record Alvo(Negocio negocio, ChecklistItem tarefa) {
    }

    /** O negócio travado e a tarefa, já conferido que quem pede pode mexer nela. */
    private Alvo alvo(RecorteDeAcesso recorte, UUID negocioId, UUID tarefaId) {
        // Trava antes de ler, para conferir o estado que vale. Travar não revela nada:
        // quem não enxerga o negócio recebe 404 logo em seguida.
        negocioRepo.travar(negocioId);
        Negocio n = negocios.visivel(recorte, negocioId);
        ChecklistItem t = tarefas.findById(tarefaId)
                .filter(x -> x.getNegocio().getId().equals(negocioId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Tarefa não encontrada."));

        boolean pode = switch (PapelNoNegocio.de(recorte, n)) {
            case admin -> true;
            case vendedor -> t.getAtor() == ChecklistAtor.incorporadora;
            case corretor_principal -> t.getAtor() == ChecklistAtor.parceiro
                    && NegocioService.fase(n) == NegocioDetalheDto.Fase.fechamento;
            case corretor -> false;
        };
        if (!pode) throw new SemPermissaoException(NAO_E_SUA);
        if (n.getStatus() == NegocioStatus.cancelado) {
            throw new RegraDeNegocioException("Este negócio foi cancelado: o checklist não muda mais.");
        }
        return new Alvo(n, t);
    }

    /** A evidência que o banco exigia na troca de status (tarefa_exige_evidencia). */
    private void mudarStatus(ChecklistItem t, ChecklistStatus novo) {
        if (novo == t.getStatus()) return;
        if (t.getTipo() == ChecklistTipo.documento) {
            boolean temArquivo = arquivos.existsByChecklistItem_Id(t.getId());
            if (novo == ChecklistStatus.concluido && !temArquivo) {
                throw new RegraDeNegocioException("Anexe pelo menos um arquivo antes de concluir \"" + t.getTitulo() + "\".");
            }
            if (novo == ChecklistStatus.pendente && temArquivo) {
                throw new RegraDeNegocioException(
                        "\"" + t.getTitulo() + "\" tem arquivo anexado. Para reabrir, remova os arquivos.");
            }
        }
        if (t.getTipo() == ChecklistTipo.formulario && novo == ChecklistStatus.concluido) {
            UUID negocio = t.getNegocio().getId();
            if (Fechamento.ETAPA_VENDEDOR.equals(t.getEtapa())) {
                if (!fichasVendedor.existsById(negocio)) {
                    throw new RegraDeNegocioException(
                            "Preencha os dados do vendedor antes de concluir \"" + t.getTitulo() + "\".");
                }
            } else if (!fichas.existsById(negocio)) {
                throw new RegraDeNegocioException("Preencha a ficha antes de concluir \"" + t.getTitulo() + "\".");
            }
        }
        t.setStatus(novo);
    }

    /** Dispensada, a tarefa precisa ser desfeita antes de ganhar outro desfecho. */
    private static void semDispensa(ChecklistItem t) {
        if (t.getStatus() == ChecklistStatus.nao_se_aplica) {
            throw new RegraDeNegocioException("Esta tarefa foi dispensada. Desfaça a dispensa antes.");
        }
    }

    private void carimbar(RecorteDeAcesso recorte, ChecklistItem t) {
        t.setConcluidoPor(contas.getReferenceById(recorte.usuario().id()));
        t.setConcluidoEm(OffsetDateTime.now());
    }

    /**
     * O negócio segue o checklist (negocio_seque_o_checklist): acabou o fechamento,
     * começa a trilha; reabriu uma tarefa depois disso, volta para o fechamento.
     * Reprovado conta como "falta".
     */
    private void seguirOChecklist(Negocio n) {
        if (n.getStatus() != NegocioStatus.em_fechamento && n.getStatus() != NegocioStatus.em_jornada) return;

        boolean falta = tarefas.doNegocio(n.getId()).stream()
                .anyMatch(x -> x.getStatus() != ChecklistStatus.concluido && x.getStatus() != ChecklistStatus.nao_se_aplica);

        if (!falta && n.getStatus() == NegocioStatus.em_fechamento) {
            n.setStatus(NegocioStatus.em_jornada);
            if (n.getJornadaInicio() == null) n.setJornadaInicio(OffsetDateTime.now());
            imoveis.travar(n.getImovel().getId()).orElseThrow().setStatus(ImovelStatus.em_trilha);
            // Sprint 6: gerar as parcelas, o ato e o rateio aqui (gerar_parcelas).
        } else if (falta && n.getStatus() == NegocioStatus.em_jornada) {
            n.setStatus(NegocioStatus.em_fechamento);
            imoveis.travar(n.getImovel().getId()).orElseThrow().setStatus(ImovelStatus.em_negociacao);
        }
    }

    private static String texto(String t) {
        return t == null || t.isBlank() ? null : t.trim();
    }
}
