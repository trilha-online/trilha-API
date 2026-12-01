package online.trilha.api.aviso;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.parceiro.Parceiro;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Aviso do sino do painel. Destinatário: a incorporadora, o corretor ou,
 * com os dois nulos, a Trilha. Nunca os dois ao mesmo tempo (o banco confere).
 */
@Entity
@Table(name = "aviso")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Aviso {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Chave de negócio: o mesmo aviso não é criado duas vezes. */
    @Column(unique = true)
    private String chave;

    @Column(nullable = false)
    private String tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AvisoGravidade gravidade = AvisoGravidade.info;

    @Column(nullable = false)
    private String titulo;

    private String texto;

    private String link;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "incorporadora_id")
    private Incorporadora incorporadora;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parceiro_id")
    private Parceiro parceiro;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
