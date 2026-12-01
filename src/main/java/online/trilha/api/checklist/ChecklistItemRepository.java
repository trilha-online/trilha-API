package online.trilha.api.checklist;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ChecklistItemRepository extends JpaRepository<ChecklistItem, UUID> {

    @Query("select t from ChecklistItem t where t.negocio.id = :negocio order by t.etapaOrdem, t.etapa, t.ordem")
    List<ChecklistItem> doNegocio(@Param("negocio") UUID negocio);
}
