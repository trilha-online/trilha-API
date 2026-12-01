package online.trilha.api.aviso;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AvisoRepository extends JpaRepository<Aviso, UUID> {
}
