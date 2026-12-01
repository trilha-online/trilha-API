package online.trilha.api.aviso;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.conta.Conta;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;

/** Marca que uma pessoa já leu um aviso (o sino é por pessoa, não por empresa). */
@Entity
@Table(name = "aviso_lido")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class AvisoLido {

    @EmbeddedId
    private AvisoLidoId id;

    @MapsId("avisoId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "aviso_id")
    private Aviso aviso;

    @MapsId("contaId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conta_id")
    private Conta conta;

    @CreationTimestamp
    @Column(name = "lido_em", nullable = false, updatable = false)
    private OffsetDateTime lidoEm;
}
