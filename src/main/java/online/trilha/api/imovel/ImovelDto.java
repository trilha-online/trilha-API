package online.trilha.api.imovel;

import java.math.BigDecimal;
import java.util.UUID;

public record ImovelDto(
        UUID id,
        UUID empreendimentoId,
        String identificacao,
        ImovelTipo tipo,
        ImovelStatus status,
        String tipologia,
        BigDecimal valor,
        BigDecimal valorReajustado,
        BigDecimal metrosQuadrados,
        BigDecimal areaTotal,
        BigDecimal areaGarden,
        Integer numQuartos,
        Integer numSuites,
        Integer numBanheiros,
        Integer numVagas,
        String posicaoSolar,
        String numeroMatricula,
        String matriculaVaga,
        boolean sacada,
        boolean churrasqueira,
        String observacao
) {

    public ImovelDto(Imovel i) {
        this(i.getId(), i.getEmpreendimento().getId(), i.getIdentificacao(), i.getTipo(), i.getStatus(),
                i.getTipologia(), i.getValor(), i.getValorReajustado(), i.getMetrosQuadrados(),
                i.getAreaTotal(), i.getAreaGarden(), i.getNumQuartos(), i.getNumSuites(),
                i.getNumBanheiros(), i.getNumVagas(), i.getPosicaoSolar(), i.getNumeroMatricula(),
                i.getMatriculaVaga(), i.isSacada(),
                i.isChurrasqueira(), i.getObservacao());
    }
}
