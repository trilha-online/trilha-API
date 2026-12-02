package online.trilha.api.checklist;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ChecklistArquivoRepository extends JpaRepository<ChecklistArquivo, UUID> {

    @Query("select a from ChecklistArquivo a where a.negocio.id = :negocio order by a.createdAt")
    List<ChecklistArquivo> doNegocio(@Param("negocio") UUID negocio);

    boolean existsByChecklistItem_Id(UUID tarefa);
}
