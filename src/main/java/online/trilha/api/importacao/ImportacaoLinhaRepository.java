package online.trilha.api.importacao;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ImportacaoLinhaRepository extends JpaRepository<ImportacaoLinha, UUID> {

    @Query("select l from ImportacaoLinha l where l.importacao.id = :importacao order by l.ordem")
    List<ImportacaoLinha> daImportacao(@Param("importacao") UUID importacao);
}
