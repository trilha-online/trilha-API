package online.trilha.api.proposta;

import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class PropostaService {

    private final PropostaRepository propostas;

    public PropostaService(PropostaRepository propostas) {
        this.propostas = propostas;
    }

    public List<PropostaDto> listar(RecorteDeAcesso recorte) {
        return visiveis(recorte).stream().map(PropostaDto::new).toList();
    }

    /** Fora do recorte = 404, igual a "não existe". */
    public PropostaDto buscar(RecorteDeAcesso recorte, UUID id) {
        return visiveis(recorte).stream()
                .filter(p -> p.getId().equals(id))
                .findFirst()
                .map(PropostaDto::new)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Proposta não encontrada."));
    }

    private List<Proposta> visiveis(RecorteDeAcesso recorte) {
        return propostas.visiveis(recorte.admin(), recorte.parceiroProprio());
    }
}
