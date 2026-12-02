package online.trilha.api.proposta;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PropostaRepository extends JpaRepository<Proposta, UUID> {

    /**
     * As propostas que o recorte enxerga: admin vê todas; o corretor vê as que é
     * principal e as em que divide a comissão. O vendedor não vê propostas
     * (só o negócio, depois de aceita), então não entra no filtro.
     */
    @Query(nativeQuery = true, value = """
            select p.* from proposta p
             where cast(:admin as boolean)
                or p.parceiro_id = cast(:parceiro as uuid)
                or exists (select 1 from proposta_corretor pc
                            where pc.proposta_id = p.id
                              and pc.parceiro_id = cast(:parceiro as uuid))
             order by p.created_at desc
            """)
    List<Proposta> visiveis(@Param("admin") boolean admin, @Param("parceiro") UUID parceiro);

    long countByEmpreendimento_Id(UUID empreendimento);

    long countByImovel_Id(UUID imovel);

    /** O comprador tem proposta que ainda prende o CPF? Enviada, em análise e aceita prendem; as outras liberam. */
    @Query(nativeQuery = true, value = """
            select exists (select 1 from proposta
                            where comprador_id = :comprador and status in ('enviada', 'em_analise', 'aceita'))
            """)
    boolean temPropostaAberta(@Param("comprador") UUID comprador);

    /** A proposta travada até o fim da transação: duas decisões ao mesmo tempo esperam uma pela outra. */
    @Query(nativeQuery = true, value = "select * from proposta where id = :id for update")
    java.util.Optional<Proposta> travar(@Param("id") UUID id);

    /**
     * Aceitar uma proposta invalida as outras ainda abertas da mesma unidade —
     * a unidade saiu do estoque. Elas não são recusadas: ninguém disse não a elas.
     */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true)
    @Query(nativeQuery = true, value = """
            update proposta set status = 'invalidada', decidida_em = now(), decidida_por = cast(:conta as uuid)
             where imovel_id = :imovel and id <> :aceita and status in ('enviada', 'em_analise')
            """)
    int invalidarConcorrentes(@Param("imovel") UUID imovel, @Param("aceita") UUID aceita, @Param("conta") UUID conta);
}
