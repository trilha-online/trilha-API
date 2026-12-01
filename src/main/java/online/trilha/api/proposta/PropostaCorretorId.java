package online.trilha.api.proposta;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

/** Chave da divisão de comissão: um corretor aparece uma vez por proposta. */
@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class PropostaCorretorId implements Serializable {

    @Column(name = "proposta_id")
    private UUID propostaId;

    @Column(name = "parceiro_id")
    private UUID parceiroId;
}
