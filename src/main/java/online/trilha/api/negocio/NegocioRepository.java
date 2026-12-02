package online.trilha.api.negocio;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface NegocioRepository extends JpaRepository<Negocio, UUID> {

    /**
     * Os negócios que o recorte enxerga: admin vê todos; o vendedor vê os da
     * incorporadora dele; o corretor vê os que é principal e os em que divide
     * a comissão (pela divisão da proposta que originou o negócio).
     */
    @Query(nativeQuery = true, value = """
            select n.* from negocio n
             where cast(:admin as boolean)
                or n.incorporadora_id = cast(:incorporadoraPropria as uuid)
                or n.parceiro_id = cast(:parceiro as uuid)
                or exists (select 1 from proposta_corretor pc
                            where pc.proposta_id = n.proposta_id
                              and pc.parceiro_id = cast(:parceiro as uuid))
             order by n.created_at desc
            """)
    List<Negocio> visiveis(@Param("admin") boolean admin,
                           @Param("incorporadoraPropria") UUID incorporadoraPropria,
                           @Param("parceiro") UUID parceiro);

    long countByEmpreendimento_Id(UUID empreendimento);

    long countByImovel_Id(UUID imovel);

    /** Trava o negócio: as escritas do checklist de um mesmo negócio passam uma de cada vez. */
    @Query(nativeQuery = true, value = "select * from negocio where id = :id for update")
    java.util.Optional<Negocio> travar(@Param("id") UUID id);
}
