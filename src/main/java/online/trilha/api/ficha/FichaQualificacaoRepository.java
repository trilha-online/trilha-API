package online.trilha.api.ficha;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface FichaQualificacaoRepository extends JpaRepository<FichaQualificacao, UUID> {
}
