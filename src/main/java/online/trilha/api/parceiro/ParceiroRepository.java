package online.trilha.api.parceiro;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ParceiroRepository extends JpaRepository<Parceiro, UUID> {
}
