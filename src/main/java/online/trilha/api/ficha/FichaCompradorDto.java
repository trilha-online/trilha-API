package online.trilha.api.ficha;

import com.fasterxml.jackson.annotation.JsonInclude;
import online.trilha.api.comum.EstadoCivil;
import online.trilha.api.comum.RegimeBens;

import java.time.OffsetDateTime;

/** A ficha de qualificação do comprador, para o contrato. Cônjuge só em casado e união estável. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FichaCompradorDto(
        String nome, String email, String telefone, String cpf, String rg, String rgEmissor,
        String endereco, String profissao, EstadoCivil estadoCivil, RegimeBens regimeBens,
        Conjuge conjuge, OffsetDateTime atualizadaEm
) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Conjuge(String nome, String email, String telefone, String cpf, String rg, String rgEmissor,
                          String endereco, String profissao) {
    }

    public FichaCompradorDto(FichaQualificacao f) {
        this(f.getNome(), f.getEmail(), f.getTelefone(), f.getCpf(), f.getRg(), f.getRgEmissor(),
                f.getEndereco(), f.getProfissao(), f.getEstadoCivil(), f.getRegimeBens(),
                f.getConjugeNome() == null ? null
                        : new Conjuge(f.getConjugeNome(), f.getConjugeEmail(), f.getConjugeTelefone(),
                        f.getConjugeCpf(), f.getConjugeRg(), f.getConjugeRgEmissor(),
                        f.getConjugeEndereco(), f.getConjugeProfissao()),
                f.getUpdatedAt());
    }
}
