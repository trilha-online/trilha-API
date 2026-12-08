package online.trilha.api.checklist;

import online.trilha.api.imovel.ImovelRepository;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioStatus;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

/**
 * O negócio segue o checklist (negocio_seque_o_checklist do painel). Quem mexe
 * no checklist — as tarefas e as fichas — chama aqui no fim, com o negócio já
 * travado e dentro da mesma transação:
 *
 *   tudo concluído ou dispensado, no fechamento → em jornada, imóvel em trilha;
 *   alguma tarefa em aberto, em jornada        → volta ao fechamento, imóvel em negociação.
 *
 * Reprovado conta como "em aberto".
 *
 * Quando a trilha começa, as parcelas nascem ali mesmo, já divididas (GeradorDeParcelas).
 * Fica para o Sprint 7: os avisos de andamento por nível.
 */
@Component
public class AndamentoDoFechamento {

    private final ChecklistItemRepository tarefas;
    private final ImovelRepository imoveis;
    private final online.trilha.api.parcela.GeradorDeParcelas parcelas;

    public AndamentoDoFechamento(ChecklistItemRepository tarefas, ImovelRepository imoveis,
                                 online.trilha.api.parcela.GeradorDeParcelas parcelas) {
        this.tarefas = tarefas;
        this.imoveis = imoveis;
        this.parcelas = parcelas;
    }

    public void seguir(Negocio n) {
        if (n.getStatus() != NegocioStatus.em_fechamento && n.getStatus() != NegocioStatus.em_jornada) return;

        boolean falta = tarefas.doNegocio(n.getId()).stream()
                .anyMatch(x -> x.getStatus() != ChecklistStatus.concluido && x.getStatus() != ChecklistStatus.nao_se_aplica);

        if (!falta && n.getStatus() == NegocioStatus.em_fechamento) {
            n.setStatus(NegocioStatus.em_jornada);
            if (n.getJornadaInicio() == null) n.setJornadaInicio(OffsetDateTime.now());
            imoveis.travar(n.getImovel().getId()).orElseThrow().setStatus(ImovelStatus.em_trilha);
            parcelas.gerar(n);
        } else if (falta && n.getStatus() == NegocioStatus.em_jornada) {
            n.setStatus(NegocioStatus.em_fechamento);
            imoveis.travar(n.getImovel().getId()).orElseThrow().setStatus(ImovelStatus.em_negociacao);
        }
    }
}
