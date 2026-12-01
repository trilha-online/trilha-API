package online.trilha.api.configfinanceiro;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Regras de cobrança e repasse e os interruptores gerais.
 * A tabela tem uma linha só, de id sempre true: lê-se, nunca se cria outra.
 */
@Entity
@Table(name = "config_financeiro")
@Getter
@Setter
@NoArgsConstructor
public class ConfigFinanceiro {

    public static final Boolean ID_UNICO = Boolean.TRUE;

    @Id
    private Boolean id = ID_UNICO;

    @Column(name = "dia_geracao", nullable = false)
    private Integer diaGeracao;

    @Column(name = "dia_vencimento", nullable = false)
    private Integer diaVencimento;

    @Column(name = "dia_repasse_inicio", nullable = false)
    private Integer diaRepasseInicio;

    @Column(name = "dia_repasse_fim", nullable = false)
    private Integer diaRepasseFim;

    @Column(name = "multa_percentual", nullable = false, precision = 5, scale = 2)
    private BigDecimal multaPercentual;

    @Column(name = "juros_mensal", nullable = false, precision = 5, scale = 2)
    private BigDecimal jurosMensal;

    @Enumerated(EnumType.STRING)
    @Column(name = "asaas_ambiente", nullable = false)
    private AsaasAmbiente asaasAmbiente;

    @Column(name = "cobranca_ligada", nullable = false)
    private boolean cobrancaLigada;

    @Column(name = "repasse_ligado", nullable = false)
    private boolean repasseLigado;

    /** WhatsApp de quem recebe os alertas das rotinas. Só números, com DDD. */
    @Column(name = "telefone_alerta")
    private String telefoneAlerta;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
