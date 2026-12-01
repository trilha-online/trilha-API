package online.trilha.api.ficha;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import online.trilha.api.comum.EstadoCivil;
import online.trilha.api.comum.RegimeBens;
import online.trilha.api.conta.Conta;
import online.trilha.api.negocio.Negocio;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Dados do comprador (e do cônjuge, se casado) para o contrato. Uma por negócio.
 * A incorporadora não lê. O banco confere que cônjuge e regime existem só para
 * casado e união estável.
 */
@Entity
@Table(name = "ficha_qualificacao")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "negocioId")
public class FichaQualificacao {

    @Id
    @Column(name = "negocio_id")
    private UUID negocioId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    private Negocio negocio;

    @Column(nullable = false)
    private String nome;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String telefone;

    @Column(nullable = false)
    private String cpf;

    @Column(nullable = false)
    private String rg;

    @Column(name = "rg_emissor", nullable = false)
    private String rgEmissor;

    @Column(nullable = false)
    private String endereco;

    @Column(nullable = false)
    private String profissao;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_civil", nullable = false)
    private EstadoCivil estadoCivil;

    @Enumerated(EnumType.STRING)
    @Column(name = "regime_bens")
    private RegimeBens regimeBens;

    @Column(name = "conjuge_nome")
    private String conjugeNome;

    @Column(name = "conjuge_email")
    private String conjugeEmail;

    @Column(name = "conjuge_telefone")
    private String conjugeTelefone;

    @Column(name = "conjuge_cpf")
    private String conjugeCpf;

    @Column(name = "conjuge_rg")
    private String conjugeRg;

    @Column(name = "conjuge_rg_emissor")
    private String conjugeRgEmissor;

    @Column(name = "conjuge_endereco")
    private String conjugeEndereco;

    @Column(name = "conjuge_profissao")
    private String conjugeProfissao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "preenchida_por")
    private Conta preenchidaPor;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
