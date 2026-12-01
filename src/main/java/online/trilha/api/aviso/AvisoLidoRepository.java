package online.trilha.api.aviso;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

public interface AvisoLidoRepository extends JpaRepository<AvisoLido, AvisoLidoId> {

    /** Dos avisos informados, os que esta conta já leu. */
    @Query("select l.id.avisoId from AvisoLido l where l.id.contaId = :conta and l.id.avisoId in :avisos")
    Set<UUID> lidosPor(@Param("conta") UUID conta, @Param("avisos") Collection<UUID> avisos);
}
