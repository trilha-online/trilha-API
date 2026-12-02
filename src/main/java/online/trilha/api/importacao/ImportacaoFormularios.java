package online.trilha.api.importacao;

import java.math.BigDecimal;
import java.util.UUID;

/** Os pedidos da tela de conferência. */
public final class ImportacaoFormularios {

    private ImportacaoFormularios() {
    }

    /** Ajuste manual numa linha. Campo ausente = não muda. */
    public record AlterarLinha(Boolean incluir, String identificacao, BigDecimal valor) {
    }

    /** Liga a importação a um empreendimento existente, ou cria um novo (com novoNome). */
    public record Vincular(UUID empreendimentoId, String novoNome, String novoEndereco) {
    }

    /** O que a aplicação fez. */
    public record Aplicada(int criadas, int atualizadas, int indisponibilizadas, UUID empreendimentoId) {
    }
}
