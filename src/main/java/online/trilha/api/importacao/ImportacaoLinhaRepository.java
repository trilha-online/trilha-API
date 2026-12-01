package online.trilha.api.importacao;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ImportacaoLinhaRepository extends JpaRepository<ImportacaoLinha, UUID> {
}
