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

    @Query(nativeQuery = true, value = "select * from repasse_lote where id = :id for update")
    java.util.Optional<RepasseLote> travar(@Param("id") UUID id);

    @Query("select l.id from RepasseLote l where l.status = online.trilha.api.repasse.LoteStatus.preparado order by l.createdAt")
    List<UUID> preparados();

    /** Presos em "enviando" desde antes do limite: a execução caiu no meio do envio. */
    @Query("select l from RepasseLote l where l.status = online.trilha.api.repasse.LoteStatus.enviando and l.updatedAt < :limite")
    List<RepasseLote> presosEnviando(@Param("limite") java.time.OffsetDateTime limite);

    /**
     * A chave Pix da ficha do vendedor mais recente dos negócios deste lote (só o
     * proprietário PF tem ficha). A ficha mais recente vale mesmo se estiver sem
     * chave — aí fica a do cadastro (igual a chave_pix_do_lote).
     */
    @Query(nativeQuery = true, value = """
            select coalesce(f.chave_pix, '') from repasse r
              join ficha_vendedor f on f.negocio_id = r.negocio_id
             where r.lote_id = :lote
             order by f.updated_at desc
             limit 1
            """)
    java.util.Optional<String> chaveDaFichaDoVendedor(@Param("lote") UUID lote);
}
