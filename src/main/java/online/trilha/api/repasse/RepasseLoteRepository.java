package online.trilha.api.repasse;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RepasseLoteRepository extends JpaRepository<RepasseLote, UUID> {
}
