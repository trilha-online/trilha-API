package online.trilha.api.parceiro;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.comum.ChavePixTipo;
import online.trilha.api.conta.Conta;
import online.trilha.api.incorporadora.Incorporadora;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Imobiliária ou corretor. Sem incorporadora = Parceiro Trilha (independente). */
@Entity
@Table(name = "parceiro")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Parceiro {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conta_id")
    private Conta conta;

    /** Nulo = Parceiro Trilha, que vende qualquer unidade. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "incorporadora_id")
    private Incorporadora incorporadora;

    @Column(nullable = false)
    private String nome;

    private String documento;

    private String creci;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String telefone;

    private String endereco;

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

    @Column(nullable = false)
    private boolean ativo = true;

    /** 'proposta' + inativo + sem conta = fila de aprovação. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "parceiro_origem")
    private ParceiroOrigem origem = ParceiroOrigem.cadastro;

    /** Presente = convite de primeiro acesso em aberto. Queimado quando o login é criado. */
    @Column(name = "convite_token")
    private String conviteToken;

    @Column(name = "convite_expira_em")
    private OffsetDateTime conviteExpiraEm;

    @Column(name = "convite_enviado_em")
    private OffsetDateTime conviteEnviadoEm;

    @Column(name = "convite_canal")
    private String conviteCanal;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
