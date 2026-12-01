package online.trilha.api.parcela;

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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Uma mensalidade da trilha. O rateio (vendedor + corretores + Trilha) é
 * congelado quando a parcela nasce, e o banco confere que ele fecha com o valor.
 */
@Entity
@Table(name = "parcela")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Parcela {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;

    /** Posição na trilha (1, 2, 3...). Única por negócio. */
    @Column(nullable = false)
    private Integer numero;

    @Column(nullable = false)
    private LocalDate vencimento;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal valor;

    @Column(name = "valor_vendedor", precision = 14, scale = 2)
    private BigDecimal valorVendedor;

    /** Soma dos corretores. O detalhe por corretor está nos repasses. */
    @Column(name = "valor_corretores", precision = 14, scale = 2)
    private BigDecimal valorCorretores;

    /** Gestão + sobra da comissão. Fica com a Trilha; não gera repasse. */
    @Column(name = "valor_trilha", precision = 14, scale = 2)
    private BigDecimal valorTrilha;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "parcela_status")
    private ParcelaStatus status = ParcelaStatus.aberta;

    /** Quanto entrou de fato (pode incluir multa e juros). */
    @Column(name = "valor_pago", precision = 14, scale = 2)
    private BigDecimal valorPago;

    /** Existe se e somente se a parcela está paga (o banco confere). */
    @Column(name = "pago_em")
    private OffsetDateTime pagoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pago_por")
    private Conta pagoPor;

    /** Paga e repassada pelo sistema antigo, antes da migração. */
    @Column(name = "paga_no_sistema_antigo", nullable = false)
    private boolean pagaNoSistemaAntigo = false;

    private String observacao;

    @Column(name = "asaas_cobranca_id")
    private String asaasCobrancaId;

    @Column(name = "asaas_status")
    private String asaasStatus;

    @Column(name = "asaas_link")
    private String asaasLink;

    /** Preenchido = a cobrança já foi gerada. É a trava contra cobrar duas vezes. */
    @Column(name = "cobranca_gerada_em")
    private OffsetDateTime cobrancaGeradaEm;

    @Column(name = "cobranca_erro")
    private String cobrancaErro;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
