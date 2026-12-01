package online.trilha.api.imovel;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.empreendimento.Empreendimento;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Uma unidade do estoque. */
@Entity
@Table(name = "imovel")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Imovel {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empreendimento_id", nullable = false)
    private Empreendimento empreendimento;

    /** Como a unidade é chamada no empreendimento (ex.: "Apto 302"). Única por empreendimento. */
    @Column(nullable = false)
    private String identificacao;

    @Column(name = "numero_matricula")
    private String numeroMatricula;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "imovel_tipo")
    private ImovelTipo tipo = ImovelTipo.apartamento;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "imovel_status")
    private ImovelStatus status = ImovelStatus.disponivel;

    @Column(precision = 14, scale = 2)
    private BigDecimal valor;

    /**
     * Valor ao fim da jornada (0,42% a.m. compostos por 24 meses). Calculado pelo
     * banco a cada gravação: a API só lê, nunca escreve.
     */
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "valor_reajustado", precision = 14, scale = 2, insertable = false, updatable = false)
    private BigDecimal valorReajustado;

    @Column(name = "metros_quadrados", precision = 8, scale = 2)
    private BigDecimal metrosQuadrados;

    @Column(name = "area_total", precision = 8, scale = 2)
    private BigDecimal areaTotal;

    @Column(name = "area_garden", precision = 8, scale = 2)
    private BigDecimal areaGarden;

    private String tipologia;

    @Column(name = "posicao_solar")
    private String posicaoSolar;

    @Column(name = "num_quartos")
    private Integer numQuartos;

    @Column(name = "num_suites")
    private Integer numSuites;

    @Column(name = "num_banheiros")
    private Integer numBanheiros;

    @Column(name = "num_vagas")
    private Integer numVagas;

    @Column(name = "matricula_vaga")
    private String matriculaVaga;

    @Column(nullable = false)
    private boolean sacada = false;

    @Column(nullable = false)
    private boolean churrasqueira = false;

    private String observacao;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
