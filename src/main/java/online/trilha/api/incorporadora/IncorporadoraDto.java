package online.trilha.api.incorporadora;

import com.fasterxml.jackson.annotation.JsonInclude;
import online.trilha.api.comum.ChavePixTipo;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Incorporadora em dois níveis. O completo (dados do responsável, bancários e
 * Pix) só para o admin e para a própria incorporadora. Para os corretores vai o
 * resumo — o suficiente para identificar quem vende. Campos ausentes não
 * aparecem no JSON.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record IncorporadoraDto(
        UUID id,
        String nome,
        IncorporadoraTipo tipo,
        Boolean ativo,
        String cnpj,
        String email,
        String telefone,
        String endereco,
        String respNome,
        String respCpf,
        String respRg,
        String respProfissao,
        String respCargo,
        String respEstadoCivil,
        String respEmail,
        String respTelefone,
        String respEndereco,
        String banco,
        String agencia,
        String contaNumero,
        String chavePix,
        ChavePixTipo chavePixTipo,
        BigDecimal percentualComissao
) {

    public static IncorporadoraDto completo(Incorporadora i) {
        return new IncorporadoraDto(i.getId(), i.getNome(), i.getTipo(), i.isAtivo(), i.getCnpj(), i.getEmail(),
                i.getTelefone(), i.getEndereco(), i.getRespNome(), i.getRespCpf(), i.getRespRg(),
                i.getRespProfissao(), i.getRespCargo(), i.getRespEstadoCivil(), i.getRespEmail(),
                i.getRespTelefone(), i.getRespEndereco(), i.getBanco(), i.getAgencia(), i.getContaNumero(),
                i.getChavePix(), i.getChavePixTipo(), i.getPercentualComissao());
    }

    public static IncorporadoraDto resumo(Incorporadora i) {
        return new IncorporadoraDto(i.getId(), i.getNome(), i.getTipo(), null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }
}
