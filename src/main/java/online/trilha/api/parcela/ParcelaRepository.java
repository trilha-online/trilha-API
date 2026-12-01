package online.trilha.api.parcela;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ParcelaRepository extends JpaRepository<Parcela, UUID> {

    /** As parcelas de um negócio, do ato (0) à última. Quem pode ver é decidido no ParcelaService. */
    @Query("select p from Parcela p where p.negocio.id = :negocio order by p.numero")
    List<Parcela> doNegocio(@Param("negocio") UUID negocio);
}
