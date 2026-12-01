package online.trilha.api.empreendimento;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface EmpreendimentoRepository extends JpaRepository<Empreendimento, UUID> {
}
