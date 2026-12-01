package online.trilha.api.checklist;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.conta.Conta;
import online.trilha.api.negocio.Negocio;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Uma tarefa do fechamento de um negócio. Cada ator só escreve nas que são dele. */
@Entity
@Table(name = "checklist_item")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class ChecklistItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;

    @Column(nullable = false)
    private String etapa;

    @Column(name = "etapa_ordem", nullable = false)
    private Integer etapaOrdem;

    @Column(nullable = false)
    private Integer ordem;

    @Column(nullable = false)
    private String titulo;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "checklist_ator")
    private ChecklistAtor ator;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "checklist_tipo")
    private ChecklistTipo tipo;

    @Column(name = "exige_validade", nullable = false)
    private boolean exigeValidade = false;

    @Column(nullable = false)
    private boolean interna = false;

    @Column(name = "pede_conjuge", nullable = false)
    private boolean pedeConjuge = false;

    private String instrucoes;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "checklist_status")
    private ChecklistStatus status = ChecklistStatus.pendente;

    /** Existe exatamente quando status = nao_se_aplica (o banco confere). */
    @Column(name = "dispensa_motivo")
    private String dispensaMotivo;

    @Column(name = "referencia_externa")
    private String referenciaExterna;

    private String observacao;

    @Column(name = "emitido_em")
    private LocalDate emitidoEm;

    @Column(name = "valido_ate")
    private LocalDate validoAte;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "concluido_por")
    private Conta concluidoPor;

    @Column(name = "concluido_em")
    private OffsetDateTime concluidoEm;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
