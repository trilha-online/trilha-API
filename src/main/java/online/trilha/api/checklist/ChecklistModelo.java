package online.trilha.api.checklist;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.incorporadora.IncorporadoraTipo;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

/** A receita do fechamento. Copiada para checklist_item quando a proposta é aceita. */
@Entity
@Table(name = "checklist_modelo")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class ChecklistModelo {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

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

    /** Tarefa interna da Trilha: não aparece para incorporadora nem corretor. */
    @Column(nullable = false)
    private boolean interna = false;

    @Column(name = "pede_conjuge", nullable = false)
    private boolean pedeConjuge = false;

    private String instrucoes;

    /** Nulo = vale para todo negócio. Preenchido = só quando o vendedor é desse tipo. */
    @Enumerated(EnumType.STRING)
    private IncorporadoraTipo vendedor;

    @Column(nullable = false)
    private boolean ativo = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
