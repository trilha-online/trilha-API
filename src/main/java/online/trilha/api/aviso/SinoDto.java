package online.trilha.api.aviso;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** O sino de quem está logado: quantos não leu e os avisos, dos mais novos para os mais antigos. */
public record SinoDto(long naoLidos, List<Item> avisos) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(UUID id, String tipo, AvisoGravidade gravidade, String titulo, String texto,
                       String link, OffsetDateTime criadoEm, boolean lido) {
    }
}
