package online.trilha.api.empreendimento;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface EmpreendimentoRepository extends JpaRepository<Empreendimento, UUID> {

    /**
     * Os empreendimentos que o recorte enxerga — as policies empreendimento_* do Supabase:
     * admin vê todos; vendedor vê os próprios ativos; corretor vinculado vê os ativos da
     * incorporadora dele; qualquer corretor vê os das propostas em que participa.
     * Os parâmetros nulos viram falso (comparar com nulo nunca é verdadeiro).
     */
    @Query(nativeQuery = true, value = """
            select e.* from empreendimento e
             where cast(:admin as boolean)
                or (e.ativo and e.incorporadora_id = cast(:incorporadoraPropria as uuid))
                or (e.ativo and e.incorporadora_id = cast(:incorporadoraVinculo as uuid))
                or exists (select 1 from proposta p
                            where p.empreendimento_id = e.id
                              and (p.parceiro_id = cast(:parceiro as uuid)
                                   or exists (select 1 from proposta_corretor pc
                                               where pc.proposta_id = p.id
                                                 and pc.parceiro_id = cast(:parceiro as uuid))))
             order by e.nome
            """)
    List<Empreendimento> visiveis(@Param("admin") boolean admin,
                                  @Param("incorporadoraPropria") UUID incorporadoraPropria,
                                  @Param("incorporadoraVinculo") UUID incorporadoraVinculo,
                                  @Param("parceiro") UUID parceiro);

    /** Um empreendimento da incorporadora com este nome, sem diferenciar maiúsculas. */
    @Query(nativeQuery = true, value = """
            select * from empreendimento
             where incorporadora_id = :incorporadora and lower(nome) = lower(:nome)
             order by created_at
             limit 1
            """)
    java.util.Optional<Empreendimento> doNomeNaIncorporadora(@Param("incorporadora") UUID incorporadora,
                                                            @Param("nome") String nome);
}
