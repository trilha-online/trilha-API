package online.trilha.api.incorporadora;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.comum.ChavePixTipo;
import online.trilha.api.conta.Conta;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Quem vende: incorporadora (PJ) ou proprietário pessoa física.
 * No proprietário PF, os dados pessoais ficam nos campos resp_*.
 */
@Entity
@Table(name = "incorporadora")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Incorporadora {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Login da incorporadora. Nulo enquanto ela não tiver acesso ao painel. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conta_id")
    private Conta conta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IncorporadoraTipo tipo = IncorporadoraTipo.incorporadora;

    @Column(nullable = false)
    private String nome;

    private String cnpj;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String telefone;

    private String endereco;

    @Column(name = "resp_nome", nullable = false)
    private String respNome;

    @Column(name = "resp_cpf", nullable = false)
    private String respCpf;

    @Column(name = "resp_rg")
    private String respRg;

    @Column(name = "resp_profissao")
    private String respProfissao;

    @Column(name = "resp_cargo")
    private String respCargo;

    @Column(name = "resp_estado_civil")
    private String respEstadoCivil;

    @Column(name = "resp_email", nullable = false)
    private String respEmail;

    @Column(name = "resp_telefone", nullable = false)
    private String respTelefone;

    @Column(name = "resp_endereco")
    private String respEndereco;

    private String banco;

    private String agencia;

    @Column(name = "conta_numero")
    private String contaNumero;

    @Column(name = "chave_pix")
    private String chavePix;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "chave_pix_tipo", columnDefinition = "chave_pix_tipo")
    private ChavePixTipo chavePixTipo;

    /** Comissão dos parceiros, em % do valor reajustado do imóvel. Padrão 6%. */
    @Column(name = "percentual_comissao", nullable = false, precision = 5, scale = 2)
    private BigDecimal percentualComissao = new BigDecimal("6.00");

    /** Desativado: o login para de enxergar qualquer coisa e o estoque sai do simulador. */
    @Column(nullable = false)
    private boolean ativo = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
