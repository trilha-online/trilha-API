package online.trilha.api.conta;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ContaRepository extends JpaRepository<Conta, UUID> {

    /** Login sem diferenciar maiúsculas — o mesmo critério do índice único do banco. */
    @Query("select c from Conta c where lower(c.email) = lower(:email)")
    Optional<Conta> buscarPorEmailDeLogin(@Param("email") String email);
}
