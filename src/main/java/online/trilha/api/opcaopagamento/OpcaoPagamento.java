package online.trilha.api.opcaopagamento;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.incorporadora.Incorporadora;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Uma das até 4 formas de pagamento que a incorporadora oferece.
 * Sem empreendimento = padrão da incorporadora; com empreendimento = só daquele.
 */
@Entity
@Table(name = "opcao_pagamento")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class OpcaoPagamento {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "incorporadora_id", nullable = false)
    private Incorporadora incorporadora;

    // O banco confere que o empreendimento é da mesma incorporadora (chave composta).
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "empreendimento_id")
    private Empreendimento empreendimento;

    /** Posição na tela, de 1 a 4. */
    @Column(nullable = false)
    private Short ordem;

    @Column(name = "percentual_entrada", nullable = false, precision = 5, scale = 2)
    private BigDecimal percentualEntrada;

    /** Parte da entrada paga no ato. Nunca maior que a entrada. */
    @Column(name = "percentual_ato", nullable = false, precision = 5, scale = 2)
    private BigDecimal percentualAto = BigDecimal.ZERO;

    /** De 12 a 36 meses. */
    @Column(name = "prazo_meses", nullable = false)
    private Short prazoMeses;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
