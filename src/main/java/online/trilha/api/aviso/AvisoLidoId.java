package online.trilha.api.aviso;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

/** Chave de "quem leu qual aviso": uma leitura por pessoa por aviso. */
@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class AvisoLidoId implements Serializable {

    @Column(name = "aviso_id")
    private UUID avisoId;

    @Column(name = "conta_id")
    private UUID contaId;
}
