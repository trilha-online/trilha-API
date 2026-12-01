package online.trilha.api.repasse;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.parceiro.Parceiro;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Um Pix por pessoa por janela de repasse: a soma dos repasses prontos daquele
 * beneficiário. Lote de vendedor aponta para a incorporadora; de corretor, para o parceiro.
 */
@Entity
@Table(name = "repasse_lote")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class RepasseLote {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Dia da janela de repasse a que o lote pertence. */
    @Column(name = "data_ref", nullable = false)
    private LocalDate dataRef;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "repasse_beneficiario")
    private RepasseBeneficiario beneficiario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "incorporadora_id")
    private Incorporadora incorporadora;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parceiro_id")
    private Parceiro parceiro;

    @Column(name = "nome_beneficiario")
    private String nomeBeneficiario;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal valor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LoteStatus status = LoteStatus.preparado;

    @Column(name = "chave_pix")
    private String chavePix;

    @Column(name = "chave_pix_tipo")
    private String chavePixTipo;

    @Column(name = "asaas_transferencia_id")
    private String asaasTransferenciaId;

    @Column(name = "asaas_status")
    private String asaasStatus;

    private String erro;

    @Column(nullable = false)
    private Integer tentativas = 0;

    /** Linha do tempo do lote, em JSON. Texto por enquanto; ganha tipo quando o repasse for escrito. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String historico = "[]";

    @Column(name = "enviado_em")
    private OffsetDateTime enviadoEm;

    @Column(name = "concluido_em")
    private OffsetDateTime concluidoEm;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
