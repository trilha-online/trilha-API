package online.trilha.api.ficha;

import com.fasterxml.jackson.annotation.JsonInclude;
import online.trilha.api.comum.EstadoCivil;

import java.time.OffsetDateTime;

/** A ficha do proprietário pessoa física, para o contrato e o repasse. Cônjuge só em casado e união estável. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FichaVendedorDto(
        String nome, String email, String telefone, String cpf, String rg,
        String endereco, String profissao, EstadoCivil estadoCivil, Conjuge conjuge,
        String banco, String agencia, String contaNumero, String chavePix,
        OffsetDateTime atualizadaEm
) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Conjuge(String nome, String email, String telefone, String cpf, String rg,
                          String endereco, String profissao) {
    }

    public FichaVendedorDto(FichaVendedor f) {
        this(f.getNome(), f.getEmail(), f.getTelefone(), f.getCpf(), f.getRg(),
                f.getEndereco(), f.getProfissao(), f.getEstadoCivil(),
                f.getConjugeNome() == null ? null
                        : new Conjuge(f.getConjugeNome(), f.getConjugeEmail(), f.getConjugeTelefone(),
                        f.getConjugeCpf(), f.getConjugeRg(), f.getConjugeEndereco(), f.getConjugeProfissao()),
                f.getBanco(), f.getAgencia(), f.getContaNumero(), f.getChavePix(),
                f.getUpdatedAt());
    }
}
