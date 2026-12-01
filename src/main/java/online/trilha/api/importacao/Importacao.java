package online.trilha.api.importacao;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.conta.Conta;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.incorporadora.Incorporadora;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Uma leitura de planilha/PDF de estoque por IA, revisada antes de virar imóveis. */
@Entity
@Table(name = "importacao")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Importacao {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "incorporadora_id", nullable = false)
    private Incorporadora incorporadora;

    /** Empreendimento de destino. Nulo até a pessoa escolher ou criar. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "empreendimento_id")
    private Empreendimento empreendimento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "criado_por")
    private Conta criadoPor;

    @Column(name = "arquivo_nome")
    private String arquivoNome;

    @Column(name = "arquivo_tipo")
    private String arquivoTipo;

    @Column(name = "metodo_leitura")
    private String metodoLeitura;

    private String contexto;

    @Column(name = "empreendimento_detectado")
    private String empreendimentoDetectado;

    @Column(name = "endereco_detectado")
    private String enderecoDetectado;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "importacao_status")
    private ImportacaoStatus status = ImportacaoStatus.processando;

    private String erro;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
