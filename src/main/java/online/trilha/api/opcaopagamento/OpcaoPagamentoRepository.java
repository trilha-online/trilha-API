package online.trilha.api.opcaopagamento;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OpcaoPagamentoRepository extends JpaRepository<OpcaoPagamento, UUID> {
}
