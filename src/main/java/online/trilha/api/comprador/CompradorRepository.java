package online.trilha.api.comprador;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CompradorRepository extends JpaRepository<Comprador, UUID> {
}
