package online.trilha.api.parceiro;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParceiroRepository extends JpaRepository<Parceiro, UUID> {

    /** O cadastro de corretor da conta logada, se estiver ativo (meu_parceiro_id no Supabase). */
    @Query("select p from Parceiro p left join fetch p.incorporadora where p.conta.id = :contaId and p.ativo = true")
    Optional<Parceiro> ativoDaConta(@Param("contaId") UUID contaId);

    /**
     * Os corretores que o recorte enxerga — policies parceiro_* do Supabase: admin vê
     * todos; o corretor vê o próprio cadastro; o vendedor vê os vinculados a ele e os
     * que atendem propostas da incorporadora dele.
     */
    @Query(nativeQuery = true, value = """
            select pa.* from parceiro pa
             where cast(:admin as boolean)
                or pa.conta_id = cast(:conta as uuid)
                or pa.incorporadora_id = cast(:incorporadoraPropria as uuid)
                or exists (select 1 from proposta p
                            where p.incorporadora_id = cast(:incorporadoraPropria as uuid)
                              and (p.parceiro_id = pa.id
                                   or exists (select 1 from proposta_corretor pc
                                               where pc.proposta_id = p.id and pc.parceiro_id = pa.id)))
             order by pa.nome
            """)
    List<Parceiro> visiveis(@Param("admin") boolean admin,
                            @Param("conta") UUID conta,
                            @Param("incorporadoraPropria") UUID incorporadoraPropria);

    /** Corretores com este e-mail (sem diferenciar maiúsculas) ou este documento. Identidade é e-mail OU documento. */
    @Query(nativeQuery = true, value = """
            select * from parceiro
             where lower(email) = lower(:email)
                or (cast(:documento as text) is not null and documento = cast(:documento as text))
            """)
    List<Parceiro> porEmailOuDocumento(@Param("email") String email, @Param("documento") String documento);
}
