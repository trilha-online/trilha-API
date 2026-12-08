package online.trilha.api.parcela;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ParcelaRepository extends JpaRepository<Parcela, UUID> {

    /** As parcelas de um negócio, do ato (0) à última. Quem pode ver é decidido no ParcelaService. */
    @Query("select p from Parcela p where p.negocio.id = :negocio order by p.numero")
    List<Parcela> doNegocio(@Param("negocio") UUID negocio);

    /** Trava a parcela: dois pagamentos (ou pagamento e desfazer) da mesma parcela passam um de cada vez. */
    @Query(nativeQuery = true, value = "select * from parcela where id = :id for update")
    java.util.Optional<Parcela> travar(@Param("id") UUID id);

    /**
     * O que a rotina cobra hoje (parcelas_para_cobrar do painel): trilha em
     * andamento e liberada, parcela aberta, dividida e sem cobrança, que ainda
     * não venceu e cujo mês de vencimento já chegou ao dia de geração.
     */
    @Query(nativeQuery = true, value = """
            select p.id from parcela p
              join negocio n on n.id = p.negocio_id
             where n.status = 'em_jornada'
               and n.cobranca_automatica
               and p.status = 'aberta'
               and p.asaas_cobranca_id is null
               and p.valor_vendedor is not null
               and p.vencimento >= :hoje
               and :hoje >= make_date(cast(extract(year from p.vencimento) as int), cast(extract(month from p.vencimento) as int),
                                      (select dia_geracao from config_financeiro))
             order by p.vencimento, p.negocio_id, p.numero
             limit 200
            """)
    List<UUID> paraCobrar(@Param("hoje") java.time.LocalDate hoje);

    /** Venceram sem cobrança, em trilha liberada (parcelas_vencidas_sem_cobranca): viram alerta, não cobrança. */
    @Query(nativeQuery = true, value = """
            select p.id from parcela p
              join negocio n on n.id = p.negocio_id
             where n.status = 'em_jornada'
               and n.cobranca_automatica
               and p.status = 'aberta'
               and p.asaas_cobranca_id is null
               and p.vencimento < :hoje
             order by p.vencimento
            """)
    List<UUID> vencidasSemCobranca(@Param("hoje") java.time.LocalDate hoje);

    java.util.Optional<Parcela> findFirstByAsaasCobrancaId(String asaasCobrancaId);
}
