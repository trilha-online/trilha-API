package online.trilha.api.comprador;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Quem compra. Dado pessoal: só a Trilha lê; a incorporadora nunca alcança. */
@Entity
@Table(name = "comprador")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Comprador {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String nome;

    @Column(nullable = false)
    private String cpf;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String telefone;

    /** Id do cliente no Asaas (cus_...). Criado uma vez, reaproveitado em todas as cobranças. */
    @Column(name = "asaas_cliente_id")
    private String asaasClienteId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
