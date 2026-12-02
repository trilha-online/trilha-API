package online.trilha.api.simulador;

import online.trilha.api.empreendimento.Empreendimento;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * As leituras do simulador público. Sem login não há recorte de quem
 * pergunta, então a regra do que é público está escrita aqui, à mão — e TODA
 * leitura pública mora neste arquivo, para ela não se espalhar.
 *
 * Simulável = empreendimento ativo, de incorporadora ativa que não é
 * proprietário PF (imóvel avulso nunca vai ao público), com ao menos um imóvel
 * disponível com valor, e com opção de pagamento que valha para ele (própria
 * ou o padrão da incorporadora).
 */
public interface SimuladorRepository extends Repository<Empreendimento, UUID> {

    @Query(nativeQuery = true, value = """
            select e.* from empreendimento e
              join incorporadora i on i.id = e.incorporadora_id
             where e.ativo and i.ativo and i.tipo <> 'proprietario_pf'
               and exists (select 1 from imovel m
                            where m.empreendimento_id = e.id and m.status = 'disponivel' and m.valor is not null)
               and exists (select 1 from opcao_pagamento o
                            where o.empreendimento_id = e.id
                               or (o.empreendimento_id is null and o.incorporadora_id = e.incorporadora_id))
             order by e.nome
            """)
    List<Empreendimento> simulaveis();

    /**
     * Para a negociação da Trilha: o empreendimento no ar, de incorporadora
     * ativa — INCLUSIVE proprietário PF, que não tem opção cadastrada e só sai
     * por condição especial. Nunca usar na rota pública.
     */
    @Query(nativeQuery = true, value = """
            select e.* from empreendimento e
              join incorporadora i on i.id = e.incorporadora_id
             where e.id = :id and e.ativo and i.ativo
            """)
    java.util.Optional<Empreendimento> negociavel(@Param("id") UUID id);
}
