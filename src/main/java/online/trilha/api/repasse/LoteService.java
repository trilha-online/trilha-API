package online.trilha.api.repasse;

import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class LoteService {

    private final RepasseLoteRepository lotes;
    private final RepasseRepository repasses;

    public LoteService(RepasseLoteRepository lotes, RepasseRepository repasses) {
        this.lotes = lotes;
        this.repasses = repasses;
    }

    public List<LoteDto> listar(RecorteDeAcesso recorte) {
        return visiveis(recorte).stream().map(l -> LoteDto.de(l, recorte.admin(), null)).toList();
    }

    /** O lote com os repasses que o formam. Fora do recorte = 404. */
    public LoteDto buscar(RecorteDeAcesso recorte, UUID id) {
        RepasseLote lote = visiveis(recorte).stream()
                .filter(l -> l.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Lote de repasse não encontrado."));

        List<LoteDto.Composicao> composicao = repasses.doLote(id).stream()
                .map(r -> new LoteDto.Composicao(r.getNegocio().getId(),
                        r.getNegocio().getImovel().getIdentificacao(),
                        r.getParcela().getNumero(), r.getValor()))
                .toList();
        return LoteDto.de(lote, recorte.admin(), composicao);
    }

    private List<RepasseLote> visiveis(RecorteDeAcesso recorte) {
        return lotes.visiveis(recorte.admin(), recorte.incorporadoraPropria(), recorte.parceiroProprio());
    }
}
