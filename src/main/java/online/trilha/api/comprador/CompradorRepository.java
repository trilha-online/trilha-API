package online.trilha.api.comprador;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.UUID;

public interface CompradorRepository extends JpaRepository<Comprador, UUID> {

    Optional<Comprador> findByCpf(String cpf);

    /**
     * O comprador travado até o fim da transação: dois envios de proposta para o
     * mesmo CPF passam a acontecer um depois do outro, e o segundo enxerga a
     * proposta do primeiro (era o gatilho proposta_trava_cpf do banco).
     */
    @Query(nativeQuery = true, value = "select * from comprador where id = :id for update")
    Optional<Comprador> travar(@Param("id") UUID id);
}
