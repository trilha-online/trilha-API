-- ============================================================================
-- V2 · Venda
--
-- Proposta (o pedido de negócio numa unidade, com os números congelados do
-- dia) e a divisão da comissão entre corretores.
--
-- Origem: estrutura do Supabase em produção (pg_dump de 25/nov/2026).
-- Ficou de fora de propósito:
--   · o trigger proposta_trava_cpf ("um CPF, uma proposta aberta por vez"):
--     a regra vai para o service de proposta, com trava do comprador
--     durante o envio para dois envios simultâneos não passarem juntos.
-- ============================================================================


CREATE TYPE proposta_status AS ENUM ('enviada', 'em_analise', 'aceita', 'recusada', 'invalidada', 'cancelada');

CREATE TYPE proposta_escopo AS ENUM ('incorporadora', 'empreendimento');

-- Numeração legível das propostas (PRP-0001, PRP-0002...). Na migração de
-- dados a sequência é ajustada para continuar de onde o Supabase parou.
CREATE SEQUENCE proposta_codigo_seq;


-- ---------------------------------------------------------------- proposta

CREATE TABLE proposta (
    id                   uuid             NOT NULL DEFAULT gen_random_uuid(),
    codigo               text             NOT NULL DEFAULT ('PRP-' || lpad(nextval('proposta_codigo_seq')::text, 4, '0')),
    imovel_id            uuid             NOT NULL,
    empreendimento_id    uuid             NOT NULL,
    incorporadora_id     uuid             NOT NULL,
    parceiro_id          uuid,
    comprador_id         uuid             NOT NULL,
    status               proposta_status  NOT NULL DEFAULT 'enviada',
    origem               text             NOT NULL DEFAULT 'simulador',
    escopo               proposta_escopo  NOT NULL,
    opcao_pagamento_id   uuid,
    condicao_especial    boolean          NOT NULL DEFAULT false,
    motivo_condicao      text,
    -- Números congelados no dia da proposta.
    valor_tabela         numeric(14,2),
    valor_imovel         numeric(14,2)    NOT NULL,
    prazo_meses          integer          NOT NULL,
    percentual_ato       numeric(5,2)     NOT NULL,
    percentual_entrada   numeric(5,2)     NOT NULL,
    percentual_comissao  numeric(5,2)     NOT NULL,
    valor_base           numeric(14,2)    NOT NULL,
    valor_ato            numeric(14,2)    NOT NULL,
    valor_parcela        numeric(14,2)    NOT NULL,
    valor_entrada        numeric(14,2)    NOT NULL,
    valor_saldo          numeric(14,2)    NOT NULL,
    condicao             jsonb            NOT NULL,
    observacao           text,
    motivo_decisao       text,
    decidida_em          timestamptz,
    decidida_por         uuid,
    criada_por           uuid,
    created_at           timestamptz      NOT NULL DEFAULT now(),
    updated_at           timestamptz      NOT NULL DEFAULT now(),
    CONSTRAINT proposta_pkey PRIMARY KEY (id),
    CONSTRAINT proposta_codigo_key UNIQUE (codigo),
    CONSTRAINT proposta_imovel_id_fkey FOREIGN KEY (imovel_id) REFERENCES imovel (id) ON DELETE RESTRICT,
    CONSTRAINT proposta_empreendimento_id_fkey FOREIGN KEY (empreendimento_id) REFERENCES empreendimento (id) ON DELETE RESTRICT,
    CONSTRAINT proposta_incorporadora_id_fkey FOREIGN KEY (incorporadora_id) REFERENCES incorporadora (id) ON DELETE RESTRICT,
    CONSTRAINT proposta_parceiro_id_fkey FOREIGN KEY (parceiro_id) REFERENCES parceiro (id) ON DELETE RESTRICT,
    CONSTRAINT proposta_comprador_id_fkey FOREIGN KEY (comprador_id) REFERENCES comprador (id) ON DELETE RESTRICT,
    CONSTRAINT proposta_opcao_pagamento_id_fkey FOREIGN KEY (opcao_pagamento_id) REFERENCES opcao_pagamento (id) ON DELETE SET NULL,
    CONSTRAINT proposta_decidida_por_fkey FOREIGN KEY (decidida_por) REFERENCES conta (id) ON DELETE SET NULL,
    CONSTRAINT proposta_criada_por_fkey FOREIGN KEY (criada_por) REFERENCES conta (id) ON DELETE SET NULL,
    CONSTRAINT proposta_origem_check CHECK (origem IN ('simulador', 'trilha'))
);

CREATE INDEX proposta_imovel_idx ON proposta (imovel_id);
CREATE INDEX proposta_incorporadora_idx ON proposta (incorporadora_id);
CREATE INDEX proposta_parceiro_idx ON proposta (parceiro_id);
CREATE INDEX proposta_comprador_idx ON proposta (comprador_id);
CREATE INDEX proposta_status_idx ON proposta (status, created_at DESC);
-- Uma unidade não pode ter duas propostas aceitas.
CREATE UNIQUE INDEX proposta_uma_aceita_por_imovel ON proposta (imovel_id) WHERE status = 'aceita';

COMMENT ON TABLE proposta IS 'Pedido de negócio numa unidade, com os números congelados do dia. Quem aceita é a Trilha.';
COMMENT ON COLUMN proposta.parceiro_id IS 'Quem vendeu. Nulo = venda direta da Trilha (a comissão fica com a Trilha).';
COMMENT ON COLUMN proposta.origem IS 'simulador = enviada por corretor na página pública; trilha = aberta pela Trilha no painel.';
COMMENT ON COLUMN proposta.condicao_especial IS 'Condição definida à mão pela Trilha, fora das opções cadastradas.';
COMMENT ON COLUMN proposta.valor_tabela IS 'Valor da unidade no cadastro no dia. Difere de valor_imovel quando houve desconto na condição especial.';


-- ---------------------------------------------------------------- proposta_corretor

CREATE TABLE proposta_corretor (
    proposta_id   uuid           NOT NULL,
    parceiro_id   uuid           NOT NULL,
    principal     boolean        NOT NULL DEFAULT false,
    percentual    numeric(5,2)   NOT NULL,
    valor_total   numeric(14,2)  NOT NULL,
    valor_mensal  numeric(14,2)  NOT NULL,
    created_at    timestamptz    NOT NULL DEFAULT now(),
    CONSTRAINT proposta_corretor_pkey PRIMARY KEY (proposta_id, parceiro_id),
    CONSTRAINT proposta_corretor_proposta_id_fkey FOREIGN KEY (proposta_id) REFERENCES proposta (id) ON DELETE CASCADE,
    CONSTRAINT proposta_corretor_parceiro_id_fkey FOREIGN KEY (parceiro_id) REFERENCES parceiro (id) ON DELETE RESTRICT,
    CONSTRAINT proposta_corretor_percentual_check CHECK (percentual > 0)
);

-- Só um corretor principal por proposta.
CREATE UNIQUE INDEX proposta_corretor_um_principal ON proposta_corretor (proposta_id) WHERE principal;

COMMENT ON TABLE proposta_corretor IS 'Divisão da comissão entre corretores. O principal é o parceiro_id da proposta.';
