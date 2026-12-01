package online.trilha.api.opcaopagamento;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OpcaoPagamentoRepository extends JpaRepository<OpcaoPagamento, UUID> {

    /**
     * As opções de pagamento de uma incorporadora, se o recorte alcança — policies
     * opcao_pagamento_*: admin, o próprio vendedor e o corretor vinculado a ela.
     * O Parceiro Trilha não vê (o estoque e as condições ele consulta no simulador).
     * Padrões da incorporadora primeiro, depois as de cada empreendimento, por ordem.
     */
    @Query(nativeQuery = true, value = """
            select o.* from opcao_pagamento o
             where o.incorporadora_id = :incorporadora
               and (cast(:admin as boolean)
                    or o.incorporadora_id = cast(:incorporadoraPropria as uuid)
                    or o.incorporadora_id = cast(:incorporadoraVinculo as uuid))
             order by o.empreendimento_id nulls first, o.ordem
            """)
    List<OpcaoPagamento> visiveisDaIncorporadora(@Param("incorporadora") UUID incorporadora,
                                                 @Param("admin") boolean admin,
                                                 @Param("incorporadoraPropria") UUID incorporadoraPropria,
                                                 @Param("incorporadoraVinculo") UUID incorporadoraVinculo);

    /**
     * Todas as opções de uma incorporadora, dos dois níveis, sem recorte de quem
     * pergunta. Só para o simulador público, que já filtrou o que pode ser visto.
     */
    @Query("select o from OpcaoPagamento o where o.incorporadora.id = :incorporadora")
    List<OpcaoPagamento> daIncorporadora(@Param("incorporadora") UUID incorporadora);

    /** Apaga o padrão da incorporadora. Roda na hora, antes das inserções que o substituem. */
    @Modifying(flushAutomatically = true)
    @Query("delete from OpcaoPagamento o where o.incorporadora.id = :incorporadora and o.empreendimento is null")
    int apagarPadrao(@Param("incorporadora") UUID incorporadora);

    /** Apaga as opções próprias de um empreendimento. */
    @Modifying(flushAutomatically = true)
    @Query("delete from OpcaoPagamento o where o.empreendimento.id = :empreendimento")
    int apagarDoEmpreendimento(@Param("empreendimento") UUID empreendimento);
}
