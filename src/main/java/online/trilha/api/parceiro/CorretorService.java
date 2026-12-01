package online.trilha.api.parceiro;

import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class CorretorService {

    private final ParceiroRepository parceiros;

    public CorretorService(ParceiroRepository parceiros) {
        this.parceiros = parceiros;
    }

    public List<CorretorDto> listar(RecorteDeAcesso recorte) {
        return visiveis(recorte).stream().map(p -> paraQuemPergunta(recorte, p)).toList();
    }

    /** Fora do recorte = 404, igual a "não existe". */
    public CorretorDto buscar(RecorteDeAcesso recorte, UUID id) {
        return visiveis(recorte).stream()
                .filter(p -> p.getId().equals(id))
                .findFirst()
                .map(p -> paraQuemPergunta(recorte, p))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Corretor não encontrado."));
    }

    private List<Parceiro> visiveis(RecorteDeAcesso recorte) {
        return parceiros.visiveis(recorte.admin(), recorte.usuario().id(), recorte.incorporadoraPropria());
    }

    /** Dados completos para o admin, para o próprio corretor e para a incorporadora do vínculo. */
    private CorretorDto paraQuemPergunta(RecorteDeAcesso recorte, Parceiro p) {
        boolean proprio = p.getConta() != null && p.getConta().getId().equals(recorte.usuario().id());
        boolean vinculadoAoVendedor = p.getIncorporadora() != null
                && p.getIncorporadora().getId().equals(recorte.incorporadoraPropria());
        return recorte.admin() || proprio || vinculadoAoVendedor ? CorretorDto.completo(p) : CorretorDto.resumo(p);
    }
}
