-- ============================================================================
-- V6 · Comunicação e rotinas
--
-- Avisos do sino do painel (e quem já leu), a fila de mensagens de WhatsApp e
-- o registro das rotinas automáticas (cobrança e repasse).
--
-- Origem: estrutura do Supabase em produção (pg_dump de 25/nov/2026).
-- ============================================================================


-- ---------------------------------------------------------------- aviso

CREATE TABLE aviso (
    id                uuid         NOT NULL DEFAULT gen_random_uuid(),
    -- Chave de negócio do aviso: o mesmo aviso não é criado duas vezes.
    chave             text,
    tipo              text         NOT NULL,
    gravidade         text         NOT NULL DEFAULT 'info',
    titulo            text         NOT NULL,
    texto             text,
    link              text,
    incorporadora_id  uuid,
    parceiro_id       uuid,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT aviso_pkey PRIMARY KEY (id),
    CONSTRAINT aviso_chave_key UNIQUE (chave),
    CONSTRAINT aviso_incorporadora_id_fkey FOREIGN KEY (incorporadora_id) REFERENCES incorporadora (id) ON DELETE CASCADE,
    CONSTRAINT aviso_parceiro_id_fkey FOREIGN KEY (parceiro_id) REFERENCES parceiro (id) ON DELETE CASCADE,
    CONSTRAINT aviso_gravidade_check CHECK (gravidade IN ('info', 'atencao', 'problema')),
    -- No máximo um destinatário. Nenhum = aviso para a Trilha.
    CONSTRAINT aviso_um_destinatario CHECK (num_nonnulls(incorporadora_id, parceiro_id) <= 1)
);

CREATE INDEX aviso_recentes_idx ON aviso (created_at DESC);
CREATE INDEX aviso_incorporadora_idx ON aviso (incorporadora_id, created_at DESC) WHERE incorporadora_id IS NOT NULL;
CREATE INDEX aviso_parceiro_idx ON aviso (parceiro_id, created_at DESC) WHERE parceiro_id IS NOT NULL;

COMMENT ON COLUMN aviso.incorporadora_id IS 'Destinatário: a incorporadora ou o proprietário PF. Nulo com parceiro_id nulo = aviso da Trilha.';
COMMENT ON COLUMN aviso.parceiro_id IS 'Destinatário: o corretor. Nulo com incorporadora_id nulo = aviso da Trilha.';


-- ---------------------------------------------------------------- aviso_lido

CREATE TABLE aviso_lido (
    aviso_id  uuid         NOT NULL,
    conta_id  uuid         NOT NULL,
    lido_em   timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT aviso_lido_pkey PRIMARY KEY (aviso_id, conta_id),
    CONSTRAINT aviso_lido_aviso_id_fkey FOREIGN KEY (aviso_id) REFERENCES aviso (id) ON DELETE CASCADE,
    CONSTRAINT aviso_lido_conta_id_fkey FOREIGN KEY (conta_id) REFERENCES conta (id) ON DELETE CASCADE
);


-- ---------------------------------------------------------------- mensagem

CREATE TABLE mensagem (
    id            uuid         NOT NULL DEFAULT gen_random_uuid(),
    -- Chave de negócio: a mesma mensagem nunca entra duas vezes na fila.
    chave         text         NOT NULL,
    canal         text         NOT NULL DEFAULT 'whatsapp',
    destino       text         NOT NULL,
    destinatario  text,
    papel         text,
    assunto       text         NOT NULL,
    texto         text         NOT NULL,
    proposta_id   uuid,
    negocio_id    uuid,
    status        text         NOT NULL DEFAULT 'pendente',
    tentativas    integer      NOT NULL DEFAULT 0,
    -- Falha que não adianta tentar de novo (ex.: número inválido).
    definitivo    boolean      NOT NULL DEFAULT false,
    erro          text,
    enviada_em    timestamptz,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    updated_at    timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT mensagem_pkey PRIMARY KEY (id),
    CONSTRAINT mensagem_chave_key UNIQUE (chave),
    CONSTRAINT mensagem_proposta_id_fkey FOREIGN KEY (proposta_id) REFERENCES proposta (id) ON DELETE SET NULL,
    CONSTRAINT mensagem_negocio_id_fkey FOREIGN KEY (negocio_id) REFERENCES negocio (id) ON DELETE SET NULL,
    CONSTRAINT mensagem_canal_check CHECK (canal = 'whatsapp'),
    CONSTRAINT mensagem_papel_check CHECK (papel IN ('comprador', 'corretor', 'vendedor', 'trilha')),
    CONSTRAINT mensagem_status_check CHECK (status IN ('pendente', 'enviando', 'enviada', 'falhou'))
);

CREATE INDEX mensagem_fila_idx ON mensagem (status, created_at) WHERE status IN ('pendente', 'falhou', 'enviando');
CREATE INDEX mensagem_proposta_idx ON mensagem (proposta_id);
CREATE INDEX mensagem_negocio_idx ON mensagem (negocio_id);


-- ---------------------------------------------------------------- rotina_execucao

CREATE TABLE rotina_execucao (
    id           uuid         NOT NULL DEFAULT gen_random_uuid(),
    rotina       text         NOT NULL,
    data_ref     date         NOT NULL,
    iniciou_em   timestamptz  NOT NULL DEFAULT now(),
    terminou_em  timestamptz,
    resumo       jsonb,
    erro         text,
    CONSTRAINT rotina_execucao_pkey PRIMARY KEY (id),
    CONSTRAINT rotina_execucao_rotina_check CHECK (rotina IN ('cobranca', 'repasse'))
);

CREATE INDEX rotina_execucao_recente ON rotina_execucao (iniciou_em DESC);

COMMENT ON TABLE rotina_execucao IS 'Uma linha por execução das rotinas automáticas (cobrança e repasse), com o resumo do que foi feito. Registro de acompanhamento: a trava contra cobrar duas vezes é a própria parcela.';
