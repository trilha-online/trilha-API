package online.trilha.api.chavepix;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ChavePixAlteracaoRepository extends JpaRepository<ChavePixAlteracao, UUID> {
}
