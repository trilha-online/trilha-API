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

    /**
     * Os repasses prontos e ainda fora de lote, de negócios não cancelados,
     * TRAVADOS: duas montagens ao mesmo tempo (rotina e botão) não pegam o mesmo
     * repasse — a segunda espera, e quando entra eles já têm lote.
     */
    @Query(nativeQuery = true, value = """
            select r.* from repasse r
              join negocio n on n.id = r.negocio_id
             where r.status = 'pronto' and r.lote_id is null and r.valor > 0 and n.status <> 'cancelado'
             order by r.created_at
               for update of r
            """)
    List<Repasse> prontosSemLote();

    /** Repasse pronto de valor zero não vira Pix: é dado por concluído (de qualquer negócio, como no painel). */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            update repasse set status = 'concluido', concluido_em = now(), updated_at = now()
             where status = 'pronto' and lote_id is null and valor = 0
            """)
    int concluirZeradosSemLote();
}
