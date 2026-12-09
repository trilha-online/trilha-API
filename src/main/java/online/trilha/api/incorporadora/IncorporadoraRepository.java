package online.trilha.api.incorporadora;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IncorporadoraRepository extends JpaRepository<Incorporadora, UUID> {

    /** A incorporadora da conta logada, se estiver ativa (minha_incorporadora_id no Supabase). */
    @Query("select i.id from Incorporadora i where i.conta.id = :contaId and i.ativo = true")
    Optional<UUID> idAtivaDaConta(@Param("contaId") UUID contaId);

    /**
     * As incorporadoras que o recorte enxerga — policies incorporadora_* do Supabase:
     * admin vê todas; o vendedor vê a própria (mesmo desativada, para ver o próprio
     * cadastro); o corretor vinculado vê a do vínculo; qualquer corretor vê as das
     * propostas em que participa.
     */
    @Query(nativeQuery = true, value = """
            select i.* from incorporadora i
             where cast(:admin as boolean)
                or i.conta_id = cast(:conta as uuid)
                or i.id = cast(:incorporadoraVinculo as uuid)
                or exists (select 1 from proposta p
                            where p.incorporadora_id = i.id
                              and (p.parceiro_id = cast(:parceiro as uuid)
                                   or exists (select 1 from proposta_corretor pc
                                               where pc.proposta_id = p.id
                                                 and pc.parceiro_id = cast(:parceiro as uuid))))
             order by i.nome
            """)
    List<Incorporadora> visiveis(@Param("admin") boolean admin,
                                 @Param("conta") UUID conta,
                                 @Param("incorporadoraVinculo") UUID incorporadoraVinculo,
                                 @Param("parceiro") UUID parceiro);

    /**
     * A incorporadora travada até o fim da transação. Quem troca as opções de
     * pagamento trava antes: duas trocas ao mesmo tempo esperam uma pela outra,
     * em vez de apagarem e inserirem misturadas.
     */
    @Query(nativeQuery = true, value = "select * from incorporadora where id = :id for update")
    Optional<Incorporadora> travar(@Param("id") UUID id);

    /** A conta é de um proprietário pessoa física (no texto, "proprietário", não "incorporadora")? */
    @Query("select count(i) > 0 from Incorporadora i where i.conta.id = :conta "
            + "and i.tipo = online.trilha.api.incorporadora.IncorporadoraTipo.proprietario_pf")
    boolean temProprietarioPf(@Param("conta") UUID conta);
}
