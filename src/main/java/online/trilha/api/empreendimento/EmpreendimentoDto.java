package online.trilha.api.empreendimento;

import java.util.UUID;

public record EmpreendimentoDto(UUID id, String nome, String endereco, UUID incorporadoraId, boolean ativo) {

    public EmpreendimentoDto(Empreendimento e) {
        this(e.getId(), e.getNome(), e.getEndereco(), e.getIncorporadora().getId(), e.isAtivo());
    }
}
