package online.trilha.api.checklist;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ChecklistModeloRepository extends JpaRepository<ChecklistModelo, UUID> {

    /**
     * A receita do fechamento para um tipo de vendedor: a receita comum (sem
     * vendedor) mais o que é específico dele ('incorporadora' ou 'proprietario_pf').
     */
    @Query(nativeQuery = true, value = """
            select * from checklist_modelo
             where ativo and (vendedor is null or vendedor = :vendedor)
             order by etapa_ordem, etapa, ordem
            """)
    List<ChecklistModelo> receitaPara(@Param("vendedor") String vendedor);
}
