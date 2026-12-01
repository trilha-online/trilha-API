package online.trilha.api.rotina;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RotinaExecucaoRepository extends JpaRepository<RotinaExecucao, UUID> {
}
