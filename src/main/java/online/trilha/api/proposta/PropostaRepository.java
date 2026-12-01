package online.trilha.api.proposta;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PropostaRepository extends JpaRepository<Proposta, UUID> {
}
