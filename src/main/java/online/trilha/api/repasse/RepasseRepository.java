package online.trilha.api.repasse;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RepasseRepository extends JpaRepository<Repasse, UUID> {
}
