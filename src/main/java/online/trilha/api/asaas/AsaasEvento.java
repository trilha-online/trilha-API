package online.trilha.api.asaas;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;

/**
 * Um aviso (webhook) recebido do Asaas. O id é o do próprio Asaas: aviso
 * repetido bate na chave e não é processado duas vezes. O payload tem dado
 * pessoal do comprador — só a Trilha lê.
 */
@Entity
@Table(name = "asaas_evento")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class AsaasEvento {

    @Id
    private String id;

    @Column(nullable = false)
    private String evento;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String payload;

    @CreationTimestamp
    @Column(name = "recebido_em", nullable = false, updatable = false)
    private OffsetDateTime recebidoEm;

    /** Nulo = ainda não processado (ou falhou: ver erro). */
    @Column(name = "processado_em")
    private OffsetDateTime processadoEm;

    private String erro;
}
