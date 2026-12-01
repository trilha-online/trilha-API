package online.trilha.api.checklist;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ChecklistArquivoRepository extends JpaRepository<ChecklistArquivo, UUID> {
}
