package online.trilha.api.mensagem;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.proposta.Proposta;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Uma mensagem na fila de envio de WhatsApp. */
@Entity
@Table(name = "mensagem")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Mensagem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Chave de negócio: a mesma mensagem nunca entra duas vezes na fila. */
    @Column(nullable = false, unique = true)
    private String chave;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MensagemCanal canal = MensagemCanal.whatsapp;

    /** Telefone de destino. */
    @Column(nullable = false)
    private String destino;

    /** Nome de quem recebe. */
    private String destinatario;

    @Enumerated(EnumType.STRING)
    private MensagemPapel papel;

    @Column(nullable = false)
    private String assunto;

    @Column(nullable = false)
    private String texto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposta_id")
    private Proposta proposta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "negocio_id")
    private Negocio negocio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MensagemStatus status = MensagemStatus.pendente;

    @Column(nullable = false)
    private Integer tentativas = 0;

    /** Falha que não adianta tentar de novo (ex.: número inválido). */
    @Column(nullable = false)
    private boolean definitivo = false;

    private String erro;

    @Column(name = "enviada_em")
    private OffsetDateTime enviadaEm;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
