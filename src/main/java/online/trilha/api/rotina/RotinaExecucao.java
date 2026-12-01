package online.trilha.api.rotina;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Uma execução de rotina automática (cobrança ou repasse), com o resumo do que
 * foi feito. Registro de acompanhamento: a trava contra cobrar duas vezes é a
 * própria parcela, não esta tabela.
 */
@Entity
@Table(name = "rotina_execucao")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class RotinaExecucao {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Rotina rotina;

    @Column(name = "data_ref", nullable = false)
    private LocalDate dataRef;

    @CreationTimestamp
    @Column(name = "iniciou_em", nullable = false, updatable = false)
    private OffsetDateTime iniciouEm;

    @Column(name = "terminou_em")
    private OffsetDateTime terminouEm;

    /** O que a rotina fez, em JSON. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String resumo;

    private String erro;
}
