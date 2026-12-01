package online.trilha.api.imovel;

import online.trilha.api.empreendimento.EmpreendimentoService;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ImovelService {

    private final ImovelRepository imoveis;
    private final EmpreendimentoService empreendimentos;

    public ImovelService(ImovelRepository imoveis, EmpreendimentoService empreendimentos) {
        this.imoveis = imoveis;
        this.empreendimentos = empreendimentos;
    }

    /** Imóveis de um empreendimento. Empreendimento fora do recorte = 404. */
    public List<Imovel> listarDoEmpreendimento(RecorteDeAcesso recorte, UUID empreendimentoId) {
        empreendimentos.buscar(recorte, empreendimentoId);
        return imoveis.visiveisDoEmpreendimento(empreendimentoId, recorte.admin(),
                recorte.incorporadoraPropria(), recorte.incorporadoraVinculo(), recorte.parceiroProprio());
    }
}
