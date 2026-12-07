package online.trilha.api.checklist;

import online.trilha.api.checklist.ChecklistDto.*;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioService;
import online.trilha.api.negocio.PapelNoNegocio;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class ChecklistService {

    private final NegocioService negocios;
    private final ChecklistItemRepository tarefas;
    private final ChecklistArquivoRepository arquivos;

    public ChecklistService(NegocioService negocios, ChecklistItemRepository tarefas,
                            ChecklistArquivoRepository arquivos) {
        this.negocios = negocios;
        this.tarefas = tarefas;
        this.arquivos = arquivos;
    }

    /**
     * O fechamento inteiro para quem participa do negócio: todos veem todas as
     * tarefas (ver o que o outro está devendo é metade do valor da tela), mas
     * os anexos só vão para quem pode abri-los. Fora do recorte = 404.
     */
    public ChecklistDto doNegocio(RecorteDeAcesso recorte, UUID negocioId) {
        Negocio negocio = negocios.visivel(recorte, negocioId);
        PapelNoNegocio papel = PapelNoNegocio.de(recorte, negocio);
        online.trilha.api.negocio.NegocioDetalheDto.Fase fase = NegocioService.fase(negocio);

        List<ChecklistItem> lista = tarefas.doNegocio(negocioId);
        Map<UUID, List<ChecklistArquivo>> anexos = arquivos.doNegocio(negocioId).stream()
                .collect(Collectors.groupingBy(a -> a.getChecklistItem().getId()));

        OptionalInt nivel = Fechamento.nivelAberto(lista);
        List<EtapaDto> etapas = Fechamento.etapas(lista).stream().map(e -> {
            int feitas = (int) e.tarefas().stream().filter(Fechamento::estaFechada).count();
            Situacao situacao = feitas == e.tarefas().size() ? Situacao.concluida
                    : nivel.isEmpty() || e.nivel() <= nivel.getAsInt() ? Situacao.liberada
                    : Situacao.bloqueada;
            List<TarefaDto> doEtapa = e.tarefas().stream()
                    .map(t -> tarefa(t, papel, fase, anexos.getOrDefault(t.getId(), List.of())))
                    .toList();
            return new EtapaDto(e.nome(), e.nivel(), situacao, feitas, e.tarefas().size(), doEtapa);
        }).toList();

        return new ChecklistDto(
                Fechamento.progresso(lista),
                Fechamento.bolaCom(lista),
                nivel.isPresent() ? nivel.getAsInt() : null,
                Fechamento.diasParado(lista, negocio.getCreatedAt(), OffsetDateTime.now()),
                etapas);
    }

    private static TarefaDto tarefa(ChecklistItem t, PapelNoNegocio papel,
                                    online.trilha.api.negocio.NegocioDetalheDto.Fase fase, List<ChecklistArquivo> anexos) {
        boolean podeAbrir = Fechamento.podeAbrirArquivos(t, papel, fase);
        return new TarefaDto(t.getId(), t.getOrdem(), t.getTitulo(), t.getAtor(), t.getTipo(),
                t.isInterna(), t.isExigeValidade(), t.isPedeConjuge(), t.getInstrucoes(),
                t.getStatus(), t.getDispensaMotivo(), t.getReferenciaExterna(), t.getObservacao(),
                t.getEmitidoEm(), t.getValidoAte(), t.getConcluidoEm(),
                podeAbrir, podeAbrir ? anexos.stream().map(ArquivoDto::new).toList() : null);
    }
}
