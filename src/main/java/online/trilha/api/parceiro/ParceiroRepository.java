package online.trilha.api.parceiro;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ParceiroRepository extends JpaRepository<Parceiro, UUID> {

    /** O cadastro de corretor da conta logada, se estiver ativo (meu_parceiro_id no Supabase). */
    @Query("select p from Parceiro p left join fetch p.incorporadora where p.conta.id = :contaId and p.ativo = true")
    Optional<Parceiro> ativoDaConta(@Param("contaId") UUID contaId);
}
