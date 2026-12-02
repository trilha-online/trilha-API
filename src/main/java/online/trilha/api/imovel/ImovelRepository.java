package online.trilha.api.imovel;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ImovelRepository extends JpaRepository<Imovel, UUID> {

    /**
     * Os imóveis de um empreendimento que o recorte enxerga — as policies imovel_* do Supabase:
     * admin vê todos; vendedor vê os dos seus empreendimentos ativos; corretor vinculado vê
     * só os disponíveis dos empreendimentos ativos da incorporadora dele; qualquer corretor
     * vê os das propostas em que participa.
     */
    @Query(nativeQuery = true, value = """
            select i.* from imovel i
              join empreendimento e on e.id = i.empreendimento_id
             where i.empreendimento_id = :empreendimento
               and (cast(:admin as boolean)
                    or (e.ativo and e.incorporadora_id = cast(:incorporadoraPropria as uuid))
                    or (i.status = 'disponivel' and e.ativo
                        and e.incorporadora_id = cast(:incorporadoraVinculo as uuid))
                    or exists (select 1 from proposta p
                                where p.imovel_id = i.id
                                  and (p.parceiro_id = cast(:parceiro as uuid)
                                       or exists (select 1 from proposta_corretor pc
                                                   where pc.proposta_id = p.id
                                                     and pc.parceiro_id = cast(:parceiro as uuid)))))
             order by i.identificacao
            """)
    List<Imovel> visiveisDoEmpreendimento(@Param("empreendimento") UUID empreendimento,
                                          @Param("admin") boolean admin,
                                          @Param("incorporadoraPropria") UUID incorporadoraPropria,
                                          @Param("incorporadoraVinculo") UUID incorporadoraVinculo,
                                          @Param("parceiro") UUID parceiro);

    /**
     * Imóveis à venda para o simulador público: disponíveis e com valor. Reservado,
     * em negociação ou em trilha não existe para o público — além de não estar à
     * venda, o desempenho de vendas da incorporadora não é assunto de quem simula.
     */
    @Query(nativeQuery = true, value = """
            select * from imovel
             where empreendimento_id = :empreendimento and status = 'disponivel' and valor is not null
             order by identificacao
            """)
    List<Imovel> aVendaDoEmpreendimento(@Param("empreendimento") UUID empreendimento);

    /**
     * Se já existe outra unidade com esta identificação no empreendimento, sem
     * diferenciar maiúsculas — o mesmo critério do índice único do banco.
     * Imóvel nulo = conferência na criação.
     */
    @Query(nativeQuery = true, value = """
            select exists (select 1 from imovel
                            where empreendimento_id = :empreendimento
                              and lower(identificacao) = lower(:identificacao)
                              and (cast(:imovel as uuid) is null or id <> cast(:imovel as uuid)))
            """)
    boolean identificacaoEmUso(@Param("empreendimento") UUID empreendimento,
                               @Param("identificacao") String identificacao,
                               @Param("imovel") UUID imovel);

    /**
     * Todas as unidades do empreendimento, travadas até o fim da transação. A
     * importação trava antes de decidir: uma proposta aceita no meio da aplicação
     * espera, em vez de a planilha atualizar uma unidade que acabou de entrar em negociação.
     */
    @Query(nativeQuery = true, value = "select * from imovel where empreendimento_id = :empreendimento for update")
    List<Imovel> travarDoEmpreendimento(@Param("empreendimento") UUID empreendimento);

    /** Todas as unidades do empreendimento, de qualquer status, sem recorte (uso interno). */
    @Query("select i from Imovel i where i.empreendimento.id = :empreendimento")
    List<Imovel> doEmpreendimento(@Param("empreendimento") UUID empreendimento);

    /** A unidade travada até o fim da transação. */
    @Query(nativeQuery = true, value = "select * from imovel where id = :id for update")
    java.util.Optional<Imovel> travar(@Param("id") UUID id);
}
