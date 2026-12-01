package online.trilha.api.importacao;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.imovel.Imovel;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Uma unidade lida pela IA, ainda em revisão. Vira imóvel quando a importação é aplicada. */
@Entity
@Table(name = "importacao_linha")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class ImportacaoLinha {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "importacao_id", nullable = false)
    private Importacao importacao;

    @Column(nullable = false)
    private Integer ordem = 0;

    private String identificacao;

    private String tipologia;

    @Column(precision = 14, scale = 2)
    private BigDecimal valor;

    @Column(name = "num_quartos")
    private Integer numQuartos;

    @Column(name = "num_suites")
    private Integer numSuites;

    @Column(name = "num_banheiros")
    private Integer numBanheiros;

    @Column(name = "num_vagas")
    private Integer numVagas;

    @Column(name = "metros_quadrados", precision = 8, scale = 2)
    private BigDecimal metrosQuadrados;

    @Column(name = "area_total", precision = 8, scale = 2)
    private BigDecimal areaTotal;

    @Column(name = "area_garden", precision = 8, scale = 2)
    private BigDecimal areaGarden;

    @Column(name = "posicao_solar")
    private String posicaoSolar;

    @Column(name = "numero_matricula")
    private String numeroMatricula;

    @Column(name = "matricula_vaga")
    private String matriculaVaga;

    private String observacao;

    /** De onde a linha veio (página, aba, linha da planilha). */
    private String origem;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "linha_acao")
    private LinhaAcao acao = LinhaAcao.criar;

    /** Imóvel já existente que esta linha atualiza (acao = atualizar). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "imovel_id")
    private Imovel imovel;

    /** Avisos da leitura para a pessoa conferir (ex.: valor fora do padrão). */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false, columnDefinition = "text[]")
    private List<String> alertas = new ArrayList<>();

    /** Desmarcada na revisão = a linha não vira imóvel. */
    @Column(nullable = false)
    private boolean incluir = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
