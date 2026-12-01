package online.trilha.api.chavepix;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.conta.Conta;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.parceiro.Parceiro;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Registro de uma troca de chave Pix. Base dos avisos ao dono da chave. */
@Entity
@Table(name = "chave_pix_alteracao")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class ChavePixAlteracao {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "dono_tipo", nullable = false)
    private ChavePixDono donoTipo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "incorporadora_id")
    private Incorporadora incorporadora;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parceiro_id")
    private Parceiro parceiro;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ChavePixOrigem origem;

    /** Preenchido quando a troca veio da ficha do vendedor de um negócio. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "negocio_id")
    private Negocio negocio;

    @Column(name = "chave_antiga")
    private String chaveAntiga;

    @Column(name = "chave_nova")
    private String chaveNova;

    @Column(name = "tipo_antigo")
    private String tipoAntigo;

    @Column(name = "tipo_novo")
    private String tipoNovo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "alterado_por")
    private Conta alteradoPor;

    @Enumerated(EnumType.STRING)
    @Column(name = "alterado_por_papel", nullable = false)
    private PapelAlteracao alteradoPorPapel;

    /** Nulo = ainda falta avisar o dono. */
    @Column(name = "dono_avisado_em")
    private OffsetDateTime donoAvisadoEm;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
