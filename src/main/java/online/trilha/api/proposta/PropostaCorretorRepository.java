package online.trilha.api.proposta;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PropostaCorretorRepository extends JpaRepository<PropostaCorretor, PropostaCorretorId> {

    /** A divisão da comissão de uma proposta, com o principal primeiro. */
    @Query("""
            select d from PropostaCorretor d join fetch d.parceiro
             where d.proposta.id = :proposta
             order by d.principal desc, d.createdAt
            """)
    List<PropostaCorretor> daProposta(@Param("proposta") UUID proposta);
}
