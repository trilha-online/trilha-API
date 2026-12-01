package online.trilha.api.negocio;

import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class NegocioService {

    private final NegocioRepository negocios;

    public NegocioService(NegocioRepository negocios) {
        this.negocios = negocios;
    }

    public List<NegocioDto> listar(RecorteDeAcesso recorte) {
        return visiveis(recorte).stream().map(NegocioDto::new).toList();
    }

    /** Fora do recorte = 404, igual a "não existe". */
    public NegocioDto buscar(RecorteDeAcesso recorte, UUID id) {
        return visiveis(recorte).stream()
                .filter(n -> n.getId().equals(id))
                .findFirst()
                .map(NegocioDto::new)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Negócio não encontrado."));
    }

    private List<Negocio> visiveis(RecorteDeAcesso recorte) {
        return negocios.visiveis(recorte.admin(), recorte.incorporadoraPropria(), recorte.parceiroProprio());
    }
}
