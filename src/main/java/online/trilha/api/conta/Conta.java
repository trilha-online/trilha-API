package online.trilha.api.conta;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Quem entra no sistema: admin da Trilha, incorporadora ou parceiro. */
@Entity
@Table(name = "conta")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Conta {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // Enum do Postgres: o columnDefinition diz ao Hibernate qual tipo do banco conferir.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "conta_tipo")
    private ContaTipo tipo;

    @Column(nullable = false)
    private String nome;

    /** E-mail de login. Único sem diferenciar maiúsculas (o banco confere). */
    private String email;

    private String telefone;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private boolean ativo = true;

    /** Conta que não pode ser desativada, apagada nem ter o tipo trocado. */
    @Column(nullable = false)
    private boolean protegido = false;

    /**
     * Senha em bcrypt. Nula = senha ainda não definida (convite em aberto).
     * Fica fora do toString e nunca vai para DTO: hash de senha não sai da API.
     */
    @ToString.Exclude
    @Column(name = "senha_hash")
    private String senhaHash;

    /** Última troca de senha. Tokens emitidos antes disso deixam de valer. */
    @Column(name = "senha_alterada_em")
    private OffsetDateTime senhaAlteradaEm;
}
