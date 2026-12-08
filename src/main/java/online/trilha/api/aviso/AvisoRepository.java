package online.trilha.api.aviso;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface AvisoRepository extends JpaRepository<Aviso, UUID> {

    /**
     * O sino de quem pergunta, dos mais novos para os mais antigos, até 100.
     * O admin vê os avisos da Trilha (sem destinatário); o vendedor, os da
     * incorporadora dele; o corretor, os dele. Mais antigo que a janela não
     * conta como novo.
     */
    @Query(nativeQuery = true, value = """
            select a.* from aviso a
             where (cast(:admin as boolean) and a.incorporadora_id is null and a.parceiro_id is null)
                or a.incorporadora_id = cast(:incorporadora as uuid)
                or a.parceiro_id = cast(:parceiro as uuid)
             order by a.created_at desc
             limit 100
            """)
    List<Aviso> doSino(@Param("admin") boolean admin,
                       @Param("incorporadora") UUID incorporadora,
                       @Param("parceiro") UUID parceiro);

    boolean existsByChave(String chave);
}
