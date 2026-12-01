-- ============================================================================
-- V4 · Dinheiro
--
-- Parcelas (com o rateio entre vendedor, corretores e Trilha), repasses por
-- parcela, lotes de repasse (um Pix por pessoa por janela), o histórico do
-- webhook do Asaas e o registro de trocas de chave Pix.
--
-- Origem: estrutura do Supabase em produção (pg_dump de 25/nov/2026).
-- Ficou de fora de propósito: os triggers de rateio, de mover repasses e de
-- registrar troca de chave Pix (viram regras no service — plano, seção 6).
--
-- As travas deste arquivo são a última defesa do dinheiro: mesmo com um erro
-- no código, o banco recusa parcela paga sem data, rateio que não fecha com o
-- valor, cobrança ou transferência do Asaas usada duas vezes, dois repasses
-- para o mesmo beneficiário na mesma parcela e evento do Asaas repetido.
--
-- Atenção: o índice repasse_um_por_beneficiario usa NULLS NOT DISTINCT, que
-- exige Postgres 15 ou mais novo na hospedagem.
-- ============================================================================


CREATE TYPE parcela_status AS ENUM ('aberta', 'paga');

CREATE TYPE repasse_status AS ENUM ('aguardando_pagamento', 'pronto', 'enviado', 'concluido', 'falhou', 'cancelado');

CREATE TYPE repasse_beneficiario AS ENUM ('vendedor', 'corretor');


-- ---------------------------------------------------------------- parcela

CREATE TABLE parcela (
    id                      uuid            NOT NULL DEFAULT gen_random_uuid(),
    negocio_id              uuid            NOT NULL,
    numero                  integer         NOT NULL,
    vencimento              date            NOT NULL,
    valor                   numeric(14,2)   NOT NULL,
    -- Rateio congelado quando a parcela nasce.
    valor_vendedor          numeric(14,2),
    valor_corretores        numeric(14,2),
    valor_trilha            numeric(14,2),
    status                  parcela_status  NOT NULL DEFAULT 'aberta',
    valor_pago              numeric(14,2),
    pago_em                 timestamptz,
    pago_por                uuid,
    paga_no_sistema_antigo  boolean         NOT NULL DEFAULT false,
    observacao              text,
    asaas_cobranca_id       text,
    asaas_status            text,
    asaas_link              text,
    cobranca_gerada_em      timestamptz,
    cobranca_erro           text,
    created_at              timestamptz     NOT NULL DEFAULT now(),
    updated_at              timestamptz     NOT NULL DEFAULT now(),
    CONSTRAINT parcela_pkey PRIMARY KEY (id),
    CONSTRAINT parcela_negocio_id_fkey FOREIGN KEY (negocio_id) REFERENCES negocio (id) ON DELETE CASCADE,
    CONSTRAINT parcela_pago_por_fkey FOREIGN KEY (pago_por) REFERENCES conta (id) ON DELETE SET NULL,
    -- Paga se e somente se tem data de pagamento.
    CONSTRAINT parcela_pago_em CHECK ((status = 'paga') = (pago_em IS NOT NULL)),
    -- Vendedor + corretores + Trilha = valor da parcela, ao centavo.
    CONSTRAINT parcela_rateio_fecha CHECK (valor_vendedor IS NULL OR valor_vendedor + valor_corretores + valor_trilha = valor),
    CONSTRAINT parcela_antiga_esta_paga CHECK (NOT paga_no_sistema_antigo OR status = 'paga')
);

CREATE UNIQUE INDEX parcela_unica ON parcela (negocio_id, numero);
CREATE UNIQUE INDEX parcela_asaas_cobranca_unica ON parcela (asaas_cobranca_id) WHERE asaas_cobranca_id IS NOT NULL;
CREATE INDEX parcela_vencimento_idx ON parcela (vencimento) WHERE status = 'aberta';

COMMENT ON COLUMN parcela.valor_vendedor IS 'Parte do vendedor nesta parcela, congelada quando a parcela nasceu.';
COMMENT ON COLUMN parcela.valor_corretores IS 'Soma da comissão dos corretores nesta parcela. O detalhe por corretor está em repasse.';
COMMENT ON COLUMN parcela.valor_trilha IS 'Gestão + sobra da comissão. Fica com a Trilha; não gera repasse.';
COMMENT ON COLUMN parcela.paga_no_sistema_antigo IS 'Paga e repassada pelo sistema antigo, antes da migração. Os repasses desta parcela ficam cancelados.';


-- ---------------------------------------------------------------- repasse_lote

CREATE TABLE repasse_lote (
    id                      uuid                  NOT NULL DEFAULT gen_random_uuid(),
    data_ref                date                  NOT NULL,
    beneficiario            repasse_beneficiario  NOT NULL,
    incorporadora_id        uuid,
    parceiro_id             uuid,
    nome_beneficiario       text,
    valor                   numeric(14,2)         NOT NULL,
    status                  text                  NOT NULL DEFAULT 'preparado',
    chave_pix               text,
    chave_pix_tipo          text,
    asaas_transferencia_id  text,
    asaas_status            text,
    erro                    text,
    tentativas              integer               NOT NULL DEFAULT 0,
    historico               jsonb                 NOT NULL DEFAULT '[]'::jsonb,
    enviado_em              timestamptz,
    concluido_em            timestamptz,
    created_at              timestamptz           NOT NULL DEFAULT now(),
    updated_at              timestamptz           NOT NULL DEFAULT now(),
    CONSTRAINT repasse_lote_pkey PRIMARY KEY (id),
    CONSTRAINT repasse_lote_incorporadora_id_fkey FOREIGN KEY (incorporadora_id) REFERENCES incorporadora (id) ON DELETE RESTRICT,
    CONSTRAINT repasse_lote_parceiro_id_fkey FOREIGN KEY (parceiro_id) REFERENCES parceiro (id) ON DELETE RESTRICT,
    CONSTRAINT repasse_lote_status_check CHECK (status IN ('preparado', 'enviando', 'enviado', 'concluido', 'falhou', 'verificar')),
    CONSTRAINT repasse_lote_valor_check CHECK (valor > 0),
    -- Lote de vendedor aponta para a incorporadora; lote de corretor, para o parceiro. Nunca os dois.
    CONSTRAINT repasse_lote_quem CHECK (
        (beneficiario = 'vendedor' AND incorporadora_id IS NOT NULL AND parceiro_id IS NULL)
        OR (beneficiario = 'corretor' AND parceiro_id IS NOT NULL AND incorporadora_id IS NULL))
);

CREATE INDEX repasse_lote_status_idx ON repasse_lote (status, data_ref DESC);
CREATE UNIQUE INDEX repasse_lote_transferencia_unica ON repasse_lote (asaas_transferencia_id) WHERE asaas_transferencia_id IS NOT NULL;

COMMENT ON TABLE repasse_lote IS 'Um Pix por pessoa por janela de repasse: soma dos repasses prontos daquele beneficiário.';


-- ---------------------------------------------------------------- repasse

CREATE TABLE repasse (
    id                      uuid                  NOT NULL DEFAULT gen_random_uuid(),
    parcela_id              uuid                  NOT NULL,
    negocio_id              uuid                  NOT NULL,
    beneficiario            repasse_beneficiario  NOT NULL,
    parceiro_id             uuid,
    valor                   numeric(14,2)         NOT NULL,
    status                  repasse_status        NOT NULL DEFAULT 'aguardando_pagamento',
    lote_id                 uuid,
    chave_pix               text,
    chave_pix_tipo          text,
    asaas_transferencia_id  text,
    asaas_status            text,
    erro                    text,
    tentativas              integer               NOT NULL DEFAULT 0,
    enviado_em              timestamptz,
    concluido_em            timestamptz,
    created_at              timestamptz           NOT NULL DEFAULT now(),
    updated_at              timestamptz           NOT NULL DEFAULT now(),
    CONSTRAINT repasse_pkey PRIMARY KEY (id),
    CONSTRAINT repasse_parcela_id_fkey FOREIGN KEY (parcela_id) REFERENCES parcela (id) ON DELETE CASCADE,
    CONSTRAINT repasse_negocio_id_fkey FOREIGN KEY (negocio_id) REFERENCES negocio (id) ON DELETE CASCADE,
    CONSTRAINT repasse_parceiro_id_fkey FOREIGN KEY (parceiro_id) REFERENCES parceiro (id) ON DELETE RESTRICT,
    CONSTRAINT repasse_lote_id_fkey FOREIGN KEY (lote_id) REFERENCES repasse_lote (id) ON DELETE SET NULL,
    CONSTRAINT repasse_valor_check CHECK (valor >= 0),
    -- Repasse de corretor tem parceiro; repasse do vendedor não tem.
    CONSTRAINT repasse_quem CHECK ((beneficiario = 'corretor') = (parceiro_id IS NOT NULL))
);

-- Um repasse por beneficiário por parcela (o vendedor, com parceiro nulo, também conta uma vez só).
CREATE UNIQUE INDEX repasse_um_por_beneficiario ON repasse (parcela_id, beneficiario, parceiro_id) NULLS NOT DISTINCT;
CREATE UNIQUE INDEX repasse_asaas_transferencia_unica ON repasse (asaas_transferencia_id) WHERE asaas_transferencia_id IS NOT NULL;
CREATE INDEX repasse_negocio_idx ON repasse (negocio_id);
CREATE INDEX repasse_lote_idx ON repasse (lote_id);
CREATE INDEX repasse_status_idx ON repasse (status);

COMMENT ON TABLE repasse IS 'O que sai para o vendedor e para cada corretor, por parcela. Valores congelados quando a parcela nasce.';


-- ---------------------------------------------------------------- asaas_evento

CREATE TABLE asaas_evento (
    -- O id é o do próprio Asaas: aviso repetido bate na chave e não entra duas vezes.
    id             text         NOT NULL,
    evento         text         NOT NULL,
    payload        jsonb        NOT NULL,
    recebido_em    timestamptz  NOT NULL DEFAULT now(),
    processado_em  timestamptz,
    erro           text,
    CONSTRAINT asaas_evento_pkey PRIMARY KEY (id)
);

COMMENT ON TABLE asaas_evento IS 'Avisos (webhooks) recebidos do Asaas. Aviso repetido não é processado duas vezes. O payload tem dado pessoal: só a Trilha lê.';


-- ---------------------------------------------------------------- chave_pix_alteracao

CREATE TABLE chave_pix_alteracao (
    id                  uuid         NOT NULL DEFAULT gen_random_uuid(),
    dono_tipo           text         NOT NULL,
    incorporadora_id    uuid,
    parceiro_id         uuid,
    origem              text         NOT NULL,
    negocio_id          uuid,
    chave_antiga        text,
    chave_nova          text,
    tipo_antigo         text,
    tipo_novo           text,
    alterado_por        uuid,
    alterado_por_papel  text         NOT NULL,
    dono_avisado_em     timestamptz,
    created_at          timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chave_pix_alteracao_pkey PRIMARY KEY (id),
    CONSTRAINT chave_pix_alteracao_incorporadora_id_fkey FOREIGN KEY (incorporadora_id) REFERENCES incorporadora (id) ON DELETE CASCADE,
    CONSTRAINT chave_pix_alteracao_parceiro_id_fkey FOREIGN KEY (parceiro_id) REFERENCES parceiro (id) ON DELETE CASCADE,
    CONSTRAINT chave_pix_alteracao_negocio_id_fkey FOREIGN KEY (negocio_id) REFERENCES negocio (id) ON DELETE SET NULL,
    CONSTRAINT chave_pix_alteracao_alterado_por_fkey FOREIGN KEY (alterado_por) REFERENCES conta (id) ON DELETE SET NULL,
    CONSTRAINT chave_pix_alteracao_dono_tipo_check CHECK (dono_tipo IN ('incorporadora', 'parceiro')),
    CONSTRAINT chave_pix_alteracao_origem_check CHECK (origem IN ('incorporadora', 'parceiro', 'ficha_vendedor')),
    CONSTRAINT chave_pix_alteracao_alterado_por_papel_check CHECK (alterado_por_papel IN ('trilha', 'incorporadora', 'parceiro', 'sistema')),
    CONSTRAINT chave_pix_alteracao_dono CHECK (
        (dono_tipo = 'incorporadora' AND incorporadora_id IS NOT NULL AND parceiro_id IS NULL)
        OR (dono_tipo = 'parceiro' AND parceiro_id IS NOT NULL AND incorporadora_id IS NULL))
);

CREATE INDEX chave_pix_alteracao_incorporadora_idx ON chave_pix_alteracao (incorporadora_id, created_at DESC) WHERE incorporadora_id IS NOT NULL;
CREATE INDEX chave_pix_alteracao_parceiro_idx ON chave_pix_alteracao (parceiro_id, created_at DESC) WHERE parceiro_id IS NOT NULL;
CREATE INDEX chave_pix_alteracao_dono_pendente_idx ON chave_pix_alteracao (created_at) WHERE dono_avisado_em IS NULL;

COMMENT ON TABLE chave_pix_alteracao IS 'Toda troca de chave Pix (incorporadora, proprietário PF, corretor). Base dos avisos de troca de chave.';
COMMENT ON COLUMN chave_pix_alteracao.dono_avisado_em IS 'Quando o dono da chave foi avisado. Nulo = ainda falta avisar. Preenchido também quando não há telefone para avisar.';
