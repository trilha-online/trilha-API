-- ============================================================================
-- V1 · Cadastros
--
-- Contas, vendedores (incorporadora ou proprietário PF), corretores,
-- compradores, empreendimentos, imóveis, opções de pagamento e a
-- configuração financeira.
--
-- Origem: estrutura do Supabase em produção (pg_dump de 25/nov/2026).
-- O que ficou de fora de propósito:
--   · a ligação conta → auth.users (o login passa a morar aqui, no Sprint 2);
--   · triggers de updated_at (quem carimba é a API);
--   · policies de RLS e funções (viram regras e services na API).
-- No banco fica só integridade: chaves, unique, check, enum e a coluna gerada.
-- ============================================================================


-- ---------------------------------------------------------------- enums

CREATE TYPE conta_tipo AS ENUM ('trilha_admin', 'incorporadora', 'parceiro');

CREATE TYPE chave_pix_tipo AS ENUM ('cpf', 'cnpj', 'email', 'telefone', 'aleatoria');

CREATE TYPE imovel_status AS ENUM ('disponivel', 'reservado', 'em_negociacao', 'em_trilha', 'indisponivel');

CREATE TYPE imovel_tipo AS ENUM ('apartamento', 'casa', 'sala_comercial', 'terreno', 'outro');

CREATE TYPE parceiro_origem AS ENUM ('cadastro', 'proposta');


-- ---------------------------------------------------------------- conta

CREATE TABLE conta (
    -- No Supabase o id vinha do auth.users. Aqui a própria base gera; na
    -- migração de dados os ids atuais são copiados como estão.
    id          uuid        NOT NULL DEFAULT gen_random_uuid(),
    tipo        conta_tipo  NOT NULL,
    nome        text        NOT NULL,
    email       text,
    telefone    text,
    created_at  timestamptz NOT NULL DEFAULT now(),
    ativo       boolean     NOT NULL DEFAULT true,
    protegido   boolean     NOT NULL DEFAULT false,
    CONSTRAINT conta_pkey PRIMARY KEY (id)
);

COMMENT ON COLUMN conta.ativo IS 'Acesso ligado.';
COMMENT ON COLUMN conta.protegido IS 'Conta que não pode ser desativada, apagada nem ter o tipo trocado pelo painel.';


-- ---------------------------------------------------------------- incorporadora

CREATE TABLE incorporadora (
    id                  uuid           NOT NULL DEFAULT gen_random_uuid(),
    conta_id            uuid,
    nome                text           NOT NULL,
    cnpj                text,
    email               text           NOT NULL,
    telefone            text           NOT NULL,
    endereco            text,
    resp_nome           text           NOT NULL,
    resp_cpf            text           NOT NULL,
    resp_rg             text,
    resp_profissao      text,
    resp_cargo          text,
    resp_estado_civil   text,
    resp_email          text           NOT NULL,
    resp_telefone       text           NOT NULL,
    resp_endereco       text,
    banco               text,
    agencia             text,
    conta_numero        text,
    chave_pix           text,
    chave_pix_tipo      chave_pix_tipo,
    created_at          timestamptz    NOT NULL DEFAULT now(),
    updated_at          timestamptz    NOT NULL DEFAULT now(),
    percentual_comissao numeric(5,2)   NOT NULL DEFAULT 6,
    tipo                text           NOT NULL DEFAULT 'incorporadora',
    ativo               boolean        NOT NULL DEFAULT true,
    CONSTRAINT incorporadora_pkey PRIMARY KEY (id),
    CONSTRAINT incorporadora_conta_id_key UNIQUE (conta_id),
    CONSTRAINT incorporadora_cnpj_key UNIQUE (cnpj),
    CONSTRAINT incorporadora_conta_id_fkey FOREIGN KEY (conta_id) REFERENCES conta (id) ON DELETE SET NULL,
    CONSTRAINT incorporadora_tipo_valido CHECK (tipo IN ('incorporadora', 'proprietario_pf')),
    CONSTRAINT incorporadora_cnpj_obrigatorio CHECK (tipo <> 'incorporadora' OR cnpj IS NOT NULL),
    CONSTRAINT incorporadora_percentual_comissao_check CHECK (percentual_comissao BETWEEN 0 AND 100)
);

CREATE INDEX incorporadora_nome_idx ON incorporadora (nome);
CREATE INDEX incorporadora_tipo_idx ON incorporadora (tipo);
CREATE UNIQUE INDEX proprietario_cpf_unico ON incorporadora (resp_cpf) WHERE tipo = 'proprietario_pf';

COMMENT ON COLUMN incorporadora.tipo IS 'Quem vende: incorporadora (PJ, com CNPJ) ou proprietário pessoa física. No PF, os dados pessoais ficam em resp_*.';
COMMENT ON COLUMN incorporadora.percentual_comissao IS 'Comissão dos parceiros imobiliários, em % do valor ajustado do imóvel. Sai da entrada, parcelada ao longo da Trilha. Padrão 6%.';
COMMENT ON COLUMN incorporadora.ativo IS 'Vendedor ativo. Desativado: o login para de enxergar qualquer coisa e o estoque sai do simulador. Não mexe nos corretores dele.';


-- ---------------------------------------------------------------- parceiro

CREATE TABLE parceiro (
    id                  uuid            NOT NULL DEFAULT gen_random_uuid(),
    conta_id            uuid,
    incorporadora_id    uuid,
    nome                text            NOT NULL,
    documento           text,
    creci               text,
    email               text            NOT NULL,
    telefone            text            NOT NULL,
    endereco            text,
    banco               text,
    agencia             text,
    conta_numero        text,
    chave_pix           text,
    chave_pix_tipo      chave_pix_tipo,
    ativo               boolean         NOT NULL DEFAULT true,
    created_at          timestamptz     NOT NULL DEFAULT now(),
    updated_at          timestamptz     NOT NULL DEFAULT now(),
    origem              parceiro_origem NOT NULL DEFAULT 'cadastro',
    convite_token       text,
    convite_expira_em   timestamptz,
    convite_enviado_em  timestamptz,
    convite_canal       text,
    CONSTRAINT parceiro_pkey PRIMARY KEY (id),
    CONSTRAINT parceiro_conta_id_key UNIQUE (conta_id),
    CONSTRAINT parceiro_conta_id_fkey FOREIGN KEY (conta_id) REFERENCES conta (id) ON DELETE SET NULL,
    CONSTRAINT parceiro_incorporadora_id_fkey FOREIGN KEY (incorporadora_id) REFERENCES incorporadora (id) ON DELETE CASCADE
);

CREATE INDEX parceiro_incorporadora_idx ON parceiro (incorporadora_id);
CREATE INDEX parceiro_nome_idx ON parceiro (nome);
CREATE INDEX parceiro_email_idx ON parceiro (lower(email));
CREATE INDEX parceiro_convite_pendente_idx ON parceiro (incorporadora_id, convite_expira_em) WHERE convite_token IS NOT NULL;
CREATE INDEX parceiro_pendente_idx ON parceiro (incorporadora_id) WHERE origem = 'proposta' AND NOT ativo;
CREATE UNIQUE INDEX parceiro_convite_token_idx ON parceiro (convite_token) WHERE convite_token IS NOT NULL;
CREATE UNIQUE INDEX parceiro_documento_unico ON parceiro (incorporadora_id, documento) WHERE documento IS NOT NULL;
CREATE UNIQUE INDEX parceiro_trilha_documento_unico ON parceiro (documento) WHERE incorporadora_id IS NULL AND documento IS NOT NULL;

COMMENT ON TABLE parceiro IS 'Imobiliária ou corretor que vende o estoque de uma incorporadora.';
COMMENT ON COLUMN parceiro.incorporadora_id IS 'Incorporadora a que o corretor é vinculado. NULO = Parceiro Trilha (independente, vende qualquer unidade).';
COMMENT ON COLUMN parceiro.origem IS '''proposta'' + ativo=false + conta_id nulo = fila de aprovação.';
COMMENT ON COLUMN parceiro.convite_token IS 'Token de primeiro acesso. Queimado assim que o login é criado — presente aqui significa convite em aberto.';
COMMENT ON COLUMN parceiro.convite_expira_em IS 'Prazo do convite (7 dias). Link vazado não vale para sempre.';
COMMENT ON COLUMN parceiro.convite_canal IS 'Por onde o convite saiu: whatsapp, email, ou nulo quando nenhum envio deu certo.';


-- ---------------------------------------------------------------- comprador

CREATE TABLE comprador (
    id                uuid        NOT NULL DEFAULT gen_random_uuid(),
    nome              text        NOT NULL,
    cpf               text        NOT NULL,
    email             text        NOT NULL,
    telefone          text        NOT NULL,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),
    asaas_cliente_id  text,
    CONSTRAINT comprador_pkey PRIMARY KEY (id)
);

CREATE UNIQUE INDEX comprador_cpf_unico ON comprador (cpf);
CREATE UNIQUE INDEX comprador_asaas_cliente_unico ON comprador (asaas_cliente_id) WHERE asaas_cliente_id IS NOT NULL;
CREATE INDEX comprador_nome_idx ON comprador (nome);

COMMENT ON TABLE comprador IS 'Quem compra. Dado pessoal: só a Trilha lê esta tabela inteira. A incorporadora nunca a alcança.';
COMMENT ON COLUMN comprador.asaas_cliente_id IS 'Id do cliente no Asaas (cus_...). Criado uma vez, reaproveitado em todas as cobranças.';


-- ---------------------------------------------------------------- empreendimento

CREATE TABLE empreendimento (
    id                uuid        NOT NULL DEFAULT gen_random_uuid(),
    incorporadora_id  uuid        NOT NULL,
    nome              text        NOT NULL,
    endereco          text,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),
    ativo             boolean     NOT NULL DEFAULT true,
    CONSTRAINT empreendimento_pkey PRIMARY KEY (id),
    -- Permite que outras tabelas exijam "este empreendimento é desta incorporadora".
    CONSTRAINT empreendimento_id_incorporadora UNIQUE (id, incorporadora_id),
    CONSTRAINT empreendimento_incorporadora_id_fkey FOREIGN KEY (incorporadora_id) REFERENCES incorporadora (id) ON DELETE CASCADE
);

CREATE INDEX empreendimento_inc_idx ON empreendimento (incorporadora_id);

COMMENT ON COLUMN empreendimento.ativo IS 'Falso = indisponível: some do simulador, do painel do corretor e do painel do vendedor; só a Trilha vê. Nada é apagado e dá para religar.';


-- ---------------------------------------------------------------- imovel

CREATE TABLE imovel (
    id                 uuid           NOT NULL DEFAULT gen_random_uuid(),
    empreendimento_id  uuid           NOT NULL,
    identificacao      text           NOT NULL,
    numero_matricula   text,
    tipo               imovel_tipo    NOT NULL DEFAULT 'apartamento',
    status             imovel_status  NOT NULL DEFAULT 'disponivel',
    valor              numeric(14,2),
    metros_quadrados   numeric(8,2),
    posicao_solar      text,
    num_quartos        integer,
    num_suites         integer,
    num_banheiros      integer,
    num_vagas          integer,
    matricula_vaga     text,
    sacada             boolean        NOT NULL DEFAULT false,
    churrasqueira      boolean        NOT NULL DEFAULT false,
    created_at         timestamptz    NOT NULL DEFAULT now(),
    updated_at         timestamptz    NOT NULL DEFAULT now(),
    tipologia          text,
    area_total         numeric(8,2),
    area_garden        numeric(8,2),
    observacao         text,
    -- Número que é consequência não se digita: o banco calcula.
    valor_reajustado   numeric(14,2)  GENERATED ALWAYS AS (round(valor * power(1.0042, 24::numeric), 2)) STORED,
    CONSTRAINT imovel_pkey PRIMARY KEY (id),
    CONSTRAINT imovel_empreendimento_id_fkey FOREIGN KEY (empreendimento_id) REFERENCES empreendimento (id) ON DELETE CASCADE
);

CREATE INDEX imovel_empreendimento_idx ON imovel (empreendimento_id);
CREATE INDEX imovel_status_idx ON imovel (status);
CREATE UNIQUE INDEX imovel_identificacao_unica ON imovel (empreendimento_id, lower(identificacao));

COMMENT ON COLUMN imovel.valor_reajustado IS 'Valor ao fim da jornada: 0,42% a.m. compostos por 24 meses. Coluna gerada — não escrever nela. Tem de bater com a calculadora da API.';


-- ---------------------------------------------------------------- opcao_pagamento

CREATE TABLE opcao_pagamento (
    id                  uuid          NOT NULL DEFAULT gen_random_uuid(),
    incorporadora_id    uuid          NOT NULL,
    ordem               smallint      NOT NULL,
    percentual_entrada  numeric(5,2)  NOT NULL,
    percentual_ato      numeric(5,2)  NOT NULL DEFAULT 0,
    prazo_meses         smallint      NOT NULL,
    created_at          timestamptz   NOT NULL DEFAULT now(),
    updated_at          timestamptz   NOT NULL DEFAULT now(),
    -- Nulo = opção padrão da incorporadora; preenchido = opção só daquele empreendimento.
    empreendimento_id   uuid,
    CONSTRAINT opcao_pagamento_pkey PRIMARY KEY (id),
    CONSTRAINT opcao_pagamento_incorporadora_id_fkey FOREIGN KEY (incorporadora_id) REFERENCES incorporadora (id) ON DELETE CASCADE,
    CONSTRAINT opcao_empreendimento_da_incorporadora FOREIGN KEY (empreendimento_id, incorporadora_id) REFERENCES empreendimento (id, incorporadora_id) ON DELETE CASCADE,
    CONSTRAINT opcao_pagamento_ordem_check CHECK (ordem BETWEEN 1 AND 4),
    CONSTRAINT opcao_pagamento_percentual_entrada_check CHECK (percentual_entrada > 0 AND percentual_entrada <= 100),
    CONSTRAINT opcao_pagamento_percentual_ato_check CHECK (percentual_ato >= 0),
    CONSTRAINT ato_cabe_na_entrada CHECK (percentual_ato <= percentual_entrada),
    CONSTRAINT opcao_pagamento_prazo_meses_check CHECK (prazo_meses BETWEEN 12 AND 36)
);

CREATE UNIQUE INDEX opcao_padrao_ordem_unica ON opcao_pagamento (incorporadora_id, ordem) WHERE empreendimento_id IS NULL;
CREATE UNIQUE INDEX opcao_empreendimento_ordem_unica ON opcao_pagamento (empreendimento_id, ordem) WHERE empreendimento_id IS NOT NULL;


-- ---------------------------------------------------------------- config_financeiro

CREATE TABLE config_financeiro (
    -- A tabela tem uma linha só: o id é sempre true.
    id                  boolean       NOT NULL DEFAULT true,
    dia_geracao         integer       NOT NULL DEFAULT 1,
    dia_vencimento      integer       NOT NULL DEFAULT 10,
    -- Janela de repasse 13–14 (decidido em 16/nov/2026: no dia 15 tudo tem de estar aprovado).
    dia_repasse_inicio  integer       NOT NULL DEFAULT 13,
    dia_repasse_fim     integer       NOT NULL DEFAULT 14,
    multa_percentual    numeric(5,2)  NOT NULL DEFAULT 10,
    juros_mensal        numeric(5,2)  NOT NULL DEFAULT 1,
    asaas_ambiente      text          NOT NULL DEFAULT 'sandbox',
    cobranca_ligada     boolean       NOT NULL DEFAULT false,
    repasse_ligado      boolean       NOT NULL DEFAULT false,
    updated_at          timestamptz   NOT NULL DEFAULT now(),
    telefone_alerta     text,
    CONSTRAINT config_financeiro_pkey PRIMARY KEY (id),
    CONSTRAINT config_financeiro_id_check CHECK (id),
    CONSTRAINT config_financeiro_dia_geracao_check CHECK (dia_geracao BETWEEN 1 AND 28),
    CONSTRAINT config_financeiro_dia_vencimento_check CHECK (dia_vencimento BETWEEN 1 AND 28),
    CONSTRAINT config_financeiro_dia_repasse_inicio_check CHECK (dia_repasse_inicio BETWEEN 1 AND 28),
    CONSTRAINT config_financeiro_dia_repasse_fim_check CHECK (dia_repasse_fim BETWEEN 1 AND 28),
    CONSTRAINT config_financeiro_janela CHECK (dia_repasse_fim >= dia_repasse_inicio),
    CONSTRAINT config_financeiro_multa_percentual_check CHECK (multa_percentual >= 0),
    CONSTRAINT config_financeiro_juros_mensal_check CHECK (juros_mensal >= 0),
    CONSTRAINT config_financeiro_asaas_ambiente_check CHECK (asaas_ambiente IN ('sandbox', 'producao'))
);

COMMENT ON TABLE config_financeiro IS 'Regras de cobrança e repasse (dias, multa, juros, ambiente do Asaas) e os interruptores gerais. Uma linha só.';
COMMENT ON COLUMN config_financeiro.telefone_alerta IS 'WhatsApp de quem recebe os alertas das rotinas. Só números, com DDD.';

-- A linha única nasce com os valores padrão: sandbox, cobrança e repasse desligados.
INSERT INTO config_financeiro (id) VALUES (true);
