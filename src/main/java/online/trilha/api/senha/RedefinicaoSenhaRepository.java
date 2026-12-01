package online.trilha.api.senha;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RedefinicaoSenhaRepository extends JpaRepository<RedefinicaoSenha, UUID> {
}
