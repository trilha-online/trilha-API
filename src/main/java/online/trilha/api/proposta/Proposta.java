package online.trilha.api.proposta;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.comprador.Comprador;
import online.trilha.api.conta.Conta;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.opcaopagamento.OpcaoPagamento;
import online.trilha.api.parceiro.Parceiro;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Pedido de negócio numa unidade. Os números ficam congelados no dia em que
 * a proposta é feita: mudar o cadastro do imóvel depois não mexe nela.
 */
@Entity
@Table(name = "proposta")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Proposta {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** PRP-0001, PRP-0002... Numerado pelo banco. */
    @Generated(event = EventType.INSERT)
    @Column(nullable = false, insertable = false, updatable = false)
    private String codigo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "imovel_id", nullable = false)
    private Imovel imovel;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empreendimento_id", nullable = false)
    private Empreendimento empreendimento;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "incorporadora_id", nullable = false)
    private Incorporadora incorporadora;

    /** Quem vendeu. Nulo = venda direta da Trilha. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parceiro_id")
    private Parceiro parceiro;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comprador_id", nullable = false)
    private Comprador comprador;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "proposta_status")
    private PropostaStatus status = PropostaStatus.enviada;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PropostaOrigem origem = PropostaOrigem.simulador;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "proposta_escopo")
    private PropostaEscopo escopo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "opcao_pagamento_id")
    private OpcaoPagamento opcaoPagamento;

    /** Condição definida à mão pela Trilha, fora das opções cadastradas. */
    @Column(name = "condicao_especial", nullable = false)
    private boolean condicaoEspecial = false;

    @Column(name = "motivo_condicao")
    private String motivoCondicao;

    // ---- números congelados no dia

    /** Valor do cadastro no dia. Difere de valorImovel quando houve desconto na condição especial. */
    @Column(name = "valor_tabela", precision = 14, scale = 2)
    private BigDecimal valorTabela;

    @Column(name = "valor_imovel", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorImovel;

    @Column(name = "prazo_meses", nullable = false)
    private Integer prazoMeses;

    @Column(name = "percentual_ato", nullable = false, precision = 5, scale = 2)
    private BigDecimal percentualAto;

    @Column(name = "percentual_entrada", nullable = false, precision = 5, scale = 2)
    private BigDecimal percentualEntrada;

    @Column(name = "percentual_comissao", nullable = false, precision = 5, scale = 2)
    private BigDecimal percentualComissao;

    @Column(name = "valor_base", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorBase;

    @Column(name = "valor_ato", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorAto;

    @Column(name = "valor_parcela", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorParcela;

    @Column(name = "valor_entrada", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorEntrada;

    @Column(name = "valor_saldo", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorSaldo;

    /**
     * Retrato completo da condição calculada no dia, em JSON. Guardado como texto
     * por enquanto; quando a calculadora existir na API, vira um objeto tipado.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String condicao;

    private String observacao;

    // ---- decisão da Trilha

    @Column(name = "motivo_decisao")
    private String motivoDecisao;

    @Column(name = "decidida_em")
    private OffsetDateTime decididaEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decidida_por")
    private Conta decididaPor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "criada_por")
    private Conta criadaPor;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
