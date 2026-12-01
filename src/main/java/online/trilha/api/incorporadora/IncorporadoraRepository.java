package online.trilha.api.incorporadora;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface IncorporadoraRepository extends JpaRepository<Incorporadora, UUID> {

    /** A incorporadora da conta logada, se estiver ativa (minha_incorporadora_id no Supabase). */
    @Query("select i.id from Incorporadora i where i.conta.id = :contaId and i.ativo = true")
    Optional<UUID> idAtivaDaConta(@Param("contaId") UUID contaId);
}
