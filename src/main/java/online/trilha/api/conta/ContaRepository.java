package online.trilha.api.conta;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContaRepository extends JpaRepository<Conta, UUID> {

    /** Login sem diferenciar maiúsculas — o mesmo critério do índice único do banco. */
    @Query("select c from Conta c where lower(c.email) = lower(:email)")
    Optional<Conta> buscarPorEmailDeLogin(@Param("email") String email);

    /**
     * Os admins ativos, travados até o fim da transação. Sem a trava, dois admins
     * desativando um ao outro ao mesmo tempo passariam juntos pela regra do
     * "último admin" e a Trilha ficaria sem nenhum.
     *
     * Consulta em SQL direto de propósito: escrito em JPQL, o Hibernate traduz o
     * valor do enum como 'trilha_admin'::ContaTipo — o nome da classe Java, que
     * não existe no banco (lá o tipo é conta_tipo).
     */
    @Query(value = "select * from conta where tipo = 'trilha_admin' and ativo for update", nativeQuery = true)
    List<Conta> travarAdminsAtivos();

    @Query(value = "select exists (select 1 from conta where tipo = 'trilha_admin')", nativeQuery = true)
    boolean existeAdmin();

    /**
     * As contas que quem pergunta enxerga: o admin, todas; o vendedor, a própria
     * e as dos corretores vinculados à incorporadora dele; os demais, a própria.
     */
    @Query(nativeQuery = true, value = """
            select c.* from conta c
             where cast(:admin as boolean)
                or c.id = cast(:conta as uuid)
                or exists (select 1 from parceiro p
                            where p.conta_id = c.id
                              and p.incorporadora_id = cast(:incorporadora as uuid))
             order by c.nome
            """)
    List<Conta> visiveis(@Param("admin") boolean admin,
                         @Param("conta") UUID conta,
                         @Param("incorporadora") UUID incorporadora);
}
