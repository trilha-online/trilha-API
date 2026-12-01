package online.trilha.api.senha;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.conta.Conta;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Um pedido de "Esqueci minha senha". Só o hash do token fica no banco: quem
 * ler a tabela não consegue usar o link. Vale uma vez e por pouco tempo.
 */
@Entity
@Table(name = "redefinicao_senha")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class RedefinicaoSenha {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conta_id", nullable = false)
    private Conta conta;

    @Column(name = "token_hash", nullable = false, unique = true)
    private String tokenHash;

    @Column(name = "expira_em", nullable = false)
    private OffsetDateTime expiraEm;

    /** Preenchido = já usado; não vale de novo. */
    @Column(name = "usado_em")
    private OffsetDateTime usadoEm;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
