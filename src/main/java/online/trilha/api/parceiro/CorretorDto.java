package online.trilha.api.parceiro;

import com.fasterxml.jackson.annotation.JsonInclude;
import online.trilha.api.comum.ChavePixTipo;

import java.util.UUID;

/**
 * Corretor em dois níveis. O completo (documento, dados bancários e Pix) só para
 * o admin, para o próprio corretor e para a incorporadora a que ele é vinculado.
 * Para a incorporadora que só recebe propostas dele vai o resumo: nome, CRECI e
 * contato, o suficiente para conduzir o negócio.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CorretorDto(
        UUID id,
        String nome,
        String creci,
        String email,
        String telefone,
        UUID incorporadoraId,
        Boolean ativo,
        String documento,
        String endereco,
        String banco,
        String agencia,
        String contaNumero,
        String chavePix,
        ChavePixTipo chavePixTipo
) {

    public static CorretorDto completo(Parceiro p) {
        return new CorretorDto(p.getId(), p.getNome(), p.getCreci(), p.getEmail(), p.getTelefone(),
                p.getIncorporadora() == null ? null : p.getIncorporadora().getId(), p.isAtivo(),
                p.getDocumento(), p.getEndereco(), p.getBanco(), p.getAgencia(), p.getContaNumero(),
                p.getChavePix(), p.getChavePixTipo());
    }

    public static CorretorDto resumo(Parceiro p) {
        return new CorretorDto(p.getId(), p.getNome(), p.getCreci(), p.getEmail(), p.getTelefone(),
                null, null, null, null, null, null, null, null, null);
    }
}
