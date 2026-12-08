package online.trilha.api.repasse;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface RepasseRepository extends JpaRepository<Repasse, UUID> {

    /**
     * Os repasses de um negócio que quem pergunta enxerga: o admin, todos; o
     * vendedor, os de beneficiário vendedor; o corretor, os dele.
     */
    @Query(nativeQuery = true, value = """
            select r.* from repasse r
              join parcela p on p.id = r.parcela_id
             where r.negocio_id = :negocio
               and (cast(:admin as boolean)
                    or (cast(:vendedor as boolean) and r.beneficiario = 'vendedor')
                    or r.parceiro_id = cast(:parceiro as uuid))
             order by p.numero, r.beneficiario, r.created_at
            """)
    List<Repasse> visiveisDoNegocio(@Param("negocio") UUID negocio,
                                    @Param("admin") boolean admin,
                                    @Param("vendedor") boolean vendedor,
                                    @Param("parceiro") UUID parceiro);

    /** Os repasses que formam um lote, na ordem da parcela. */
    @Query("select r from Repasse r join fetch r.parcela where r.lote.id = :lote order by r.parcela.numero, r.createdAt")
    List<Repasse> doLote(@Param("lote") UUID lote);

    @Query("select r from Repasse r where r.parcela.id = :parcela")
    List<Repasse> daParcela(@Param("parcela") UUID parcela);
}
