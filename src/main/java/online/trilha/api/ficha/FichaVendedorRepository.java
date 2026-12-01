package online.trilha.api.ficha;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface FichaVendedorRepository extends JpaRepository<FichaVendedor, UUID> {
}
