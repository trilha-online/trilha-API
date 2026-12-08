package online.trilha.api.repasse;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface RepasseLoteRepository extends JpaRepository<RepasseLote, UUID> {

    /**
     * Os lotes que quem pergunta enxerga: o admin, todos; o vendedor, os de
     * beneficiário vendedor da incorporadora dele; o corretor, os dele.
     * Os mais recentes primeiro.
     */
    @Query(nativeQuery = true, value = """
            select l.* from repasse_lote l
             where cast(:admin as boolean)
                or (l.beneficiario = 'vendedor' and l.incorporadora_id = cast(:incorporadora as uuid))
                or (l.beneficiario = 'corretor' and l.parceiro_id = cast(:parceiro as uuid))
             order by l.data_ref desc, l.created_at desc
            """)
    List<RepasseLote> visiveis(@Param("admin") boolean admin,
                               @Param("incorporadora") UUID incorporadora,
                               @Param("parceiro") UUID parceiro);

    java.util.Optional<RepasseLote> findFirstByAsaasTransferenciaId(String asaasTransferenciaId);
}
