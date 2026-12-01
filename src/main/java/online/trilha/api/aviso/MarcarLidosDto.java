package online.trilha.api.aviso;

import java.util.List;
import java.util.UUID;

/** Quais avisos marcar como lidos. Sem ids (ou sem corpo): todos os do sino. */
public record MarcarLidosDto(List<UUID> ids) {
}
