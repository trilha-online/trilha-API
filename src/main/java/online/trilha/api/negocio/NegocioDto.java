package online.trilha.api.negocio;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Negócio para leitura, no nível da lista: identifica o negócio e mostra o
 * andamento. Fica de fora o token do link do comprador (é a chave de acesso
 * dele) e os dados do comprador, que dependem da fase e de quem pergunta.
 */
public record NegocioDto(
        UUID id,
        String propostaCodigo,
        NegocioStatus status,
        UUID incorporadoraId,
        UUID empreendimentoId,
        String empreendimento,
        UUID imovelId,
        String unidade,
        UUID corretorPrincipalId,
        OffsetDateTime jornadaInicio,
        OffsetDateTime canceladoEm,
        OffsetDateTime criadoEm
) {

    public NegocioDto(Negocio n) {
        this(n.getId(), n.getProposta().getCodigo(), n.getStatus(),
                n.getIncorporadora().getId(),
                n.getEmpreendimento().getId(), n.getEmpreendimento().getNome(),
                n.getImovel().getId(), n.getImovel().getIdentificacao(),
                n.getParceiro() == null ? null : n.getParceiro().getId(),
                n.getJornadaInicio(), n.getCanceladoEm(), n.getCreatedAt());
    }
}
