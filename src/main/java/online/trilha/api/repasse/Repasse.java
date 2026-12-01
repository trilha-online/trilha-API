package online.trilha.api.repasse;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.parcela.Parcela;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * O que sai de uma parcela para o vendedor ou para um corretor. Valor congelado
 * quando a parcela nasce. Um por beneficiário por parcela (o banco confere).
 */
@Entity
@Table(name = "repasse")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Repasse {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parcela_id", nullable = false)
    private Parcela parcela;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "repasse_beneficiario")
    private RepasseBeneficiario beneficiario;

    /** Preenchido se e somente se o beneficiário é corretor. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parceiro_id")
    private Parceiro parceiro;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal valor;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "repasse_status")
    private RepasseStatus status = RepasseStatus.aguardando_pagamento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lote_id")
    private RepasseLote lote;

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
