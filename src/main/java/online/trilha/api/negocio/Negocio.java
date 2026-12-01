package online.trilha.api.negocio;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.comprador.Comprador;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.proposta.Proposta;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.UUID;

/** Proposta aceita em execução. Os números vivem na proposta; aqui vive o andamento. */
@Entity
@Table(name = "negocio")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Negocio {

    private static final SecureRandom ALEATORIO = new SecureRandom();

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proposta_id", nullable = false, unique = true)
    private Proposta proposta;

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
    @Column(nullable = false, columnDefinition = "negocio_status")
    private NegocioStatus status = NegocioStatus.em_fechamento;

    /** Link permanente do comprador (/acompanhar?t=). Aleatório, não adivinhável, sem expiração. */
    @Column(nullable = false, unique = true, updatable = false)
    private String token;

    @Column(name = "cancelado_motivo")
    private String canceladoMotivo;

    @Column(name = "cancelado_em")
    private OffsetDateTime canceladoEm;

    /** Quando o fechamento terminou e a trilha começou. Os meses contam daqui. */
    @Column(name = "jornada_inicio")
    private OffsetDateTime jornadaInicio;

    /** Ligada = o sistema gera as cobranças desta trilha no Asaas. Nasce desligada. */
    @Column(name = "cobranca_automatica", nullable = false)
    private boolean cobrancaAutomatica = false;

    @Column(name = "primeiro_vencimento")
    private LocalDate primeiroVencimento;

    @Column(name = "ato_vencimento")
    private LocalDate atoVencimento;

    @Column(name = "nivel_avisado", nullable = false)
    private Integer nivelAvisado = 1;

    @Column(name = "aviso_assinatura_em")
    private OffsetDateTime avisoAssinaturaEm;

    @Column(name = "aviso_trilha_em")
    private OffsetDateTime avisoTrilhaEm;

    /** Trazido do sistema antigo (Laravel): nenhum WhatsApp automático sai deste negócio. */
    @Column(name = "do_sistema_antigo", nullable = false)
    private boolean doSistemaAntigo = false;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /**
     * O token nasce aqui para nenhum caminho do código conseguir gravar um negócio sem ele.
     * 16 bytes aleatórios em hexadecimal: o mesmo formato do Supabase, então os links
     * que os compradores já têm continuam valendo depois da migração.
     */
    @PrePersist
    void gerarToken() {
        if (token == null) {
            byte[] bytes = new byte[16];
            ALEATORIO.nextBytes(bytes);
            token = HexFormat.of().formatHex(bytes);
        }
    }
}
