package online.trilha.api.importacao;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ImportacaoRepository extends JpaRepository<Importacao, UUID> {

    @Query("select i from Importacao i order by i.createdAt desc")
    List<Importacao> maisRecentes();

    /** Travada até o fim da transação: dois "aplicar" ao mesmo tempo não aplicam duas vezes. */
    @Query(nativeQuery = true, value = "select * from importacao where id = :id for update")
    Optional<Importacao> travar(@Param("id") UUID id);
}
