package online.trilha.api.incorporadora;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface IncorporadoraRepository extends JpaRepository<Incorporadora, UUID> {
}
