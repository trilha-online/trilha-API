package online.trilha.api.proposta;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.parceiro.Parceiro;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** A fatia de um corretor na comissão de uma proposta. */
@Entity
@Table(name = "proposta_corretor")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class PropostaCorretor {

    @EmbeddedId
    private PropostaCorretorId id;

    @MapsId("propostaId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proposta_id")
    private Proposta proposta;

    @MapsId("parceiroId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parceiro_id")
    private Parceiro parceiro;

    /** O principal é o mesmo parceiro da proposta. Só um por proposta. */
    @Column(nullable = false)
    private boolean principal = false;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal percentual;

    @Column(name = "valor_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorTotal;

    @Column(name = "valor_mensal", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorMensal;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
