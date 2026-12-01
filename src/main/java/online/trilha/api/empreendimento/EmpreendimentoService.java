package online.trilha.api.empreendimento;

import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class EmpreendimentoService {

    private final EmpreendimentoRepository empreendimentos;

    public EmpreendimentoService(EmpreendimentoRepository empreendimentos) {
        this.empreendimentos = empreendimentos;
    }

    public List<Empreendimento> listar(RecorteDeAcesso recorte) {
        return empreendimentos.visiveis(recorte.admin(), recorte.incorporadoraPropria(),
                recorte.incorporadoraVinculo(), recorte.parceiroProprio());
    }

    /**
     * Um empreendimento, se o recorte enxerga. Fora do recorte a resposta é a
     * mesma de "não existe": quem não pode ver também não fica sabendo que existe.
     */
    public Empreendimento buscar(RecorteDeAcesso recorte, UUID id) {
        return listar(recorte).stream()
                .filter(e -> e.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Empreendimento não encontrado."));
    }
}
