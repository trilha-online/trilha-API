-- ============================================================================
-- V5 · Importação de estoque por IA
--
-- A leitura de planilha/PDF de estoque (Gemini): a importação e cada linha
-- lida, revisadas pela pessoa antes de virarem imóveis.
--
-- Origem: estrutura do Supabase em produção (pg_dump de 25/nov/2026).
-- Ficou de fora de propósito: a função aplicar_importacao (vira service no Sprint 4).
-- ============================================================================


CREATE TYPE importacao_status AS ENUM ('processando', 'aguardando_revisao', 'aplicada', 'descartada', 'erro');

CREATE TYPE linha_acao AS ENUM ('criar', 'atualizar', 'ignorar');


-- ---------------------------------------------------------------- importacao

CREATE TABLE importacao (
    id                        uuid               NOT NULL DEFAULT gen_random_uuid(),
    incorporadora_id          uuid               NOT NULL,
    empreendimento_id         uuid,
    criado_por                uuid,
    arquivo_nome              text,
    arquivo_tipo              text,
    metodo_leitura            text,
    contexto                  text,
    empreendimento_detectado  text,
    endereco_detectado        text,
    status                    importacao_status  NOT NULL DEFAULT 'processando',
    erro                      text,
    created_at                timestamptz        NOT NULL DEFAULT now(),
    updated_at                timestamptz        NOT NULL DEFAULT now(),
    CONSTRAINT importacao_pkey PRIMARY KEY (id),
    CONSTRAINT importacao_incorporadora_id_fkey FOREIGN KEY (incorporadora_id) REFERENCES incorporadora (id) ON DELETE CASCADE,
    CONSTRAINT importacao_empreendimento_id_fkey FOREIGN KEY (empreendimento_id) REFERENCES empreendimento (id) ON DELETE SET NULL,
    CONSTRAINT importacao_criado_por_fkey FOREIGN KEY (criado_por) REFERENCES conta (id) ON DELETE SET NULL
);

CREATE INDEX importacao_incorporadora_idx ON importacao (incorporadora_id);
CREATE INDEX importacao_status_idx ON importacao (status);


-- ---------------------------------------------------------------- importacao_linha

CREATE TABLE importacao_linha (
    id                uuid           NOT NULL DEFAULT gen_random_uuid(),
    importacao_id     uuid           NOT NULL,
    ordem             integer        NOT NULL DEFAULT 0,
    identificacao     text,
    tipologia         text,
    valor             numeric(14,2),
    num_quartos       integer,
    num_suites        integer,
    num_banheiros     integer,
    num_vagas         integer,
    metros_quadrados  numeric(8,2),
    area_total        numeric(8,2),
    area_garden       numeric(8,2),
    posicao_solar     text,
    numero_matricula  text,
    matricula_vaga    text,
    observacao        text,
    origem            text,
    acao              linha_acao     NOT NULL DEFAULT 'criar',
    -- Imóvel já existente que esta linha atualiza (acao = atualizar).
    imovel_id         uuid,
    alertas           text[]         NOT NULL DEFAULT '{}',
    incluir           boolean        NOT NULL DEFAULT true,
    created_at        timestamptz    NOT NULL DEFAULT now(),
    CONSTRAINT importacao_linha_pkey PRIMARY KEY (id),
    CONSTRAINT importacao_linha_importacao_id_fkey FOREIGN KEY (importacao_id) REFERENCES importacao (id) ON DELETE CASCADE,
    CONSTRAINT importacao_linha_imovel_id_fkey FOREIGN KEY (imovel_id) REFERENCES imovel (id) ON DELETE SET NULL
);

CREATE INDEX importacao_linha_importacao_idx ON importacao_linha (importacao_id);
