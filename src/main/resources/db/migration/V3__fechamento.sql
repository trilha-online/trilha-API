-- ============================================================================
-- V3 · Fechamento
--
-- O negócio (proposta aceita em execução), o checklist do fechamento com
-- seus arquivos, e as fichas de comprador e vendedor para o contrato.
--
-- Origem: estrutura do Supabase em produção (pg_dump de 25/nov/2026).
-- Diferenças de propósito:
--   · negocio.token sem valor padrão no banco: quem gera é a API (16 bytes
--     aleatórios em hexadecimal, como hoje), sem depender da extensão pgcrypto;
--   · checklist_item.arquivo_path não veio: estava sem uso desde a sprint 4.1
--     do painel (os arquivos moram em checklist_arquivo);
--   · os triggers do checklist e das fichas viram regras no service
--     (lista no plano de migração, seção 6).
-- ============================================================================


CREATE TYPE negocio_status AS ENUM ('em_fechamento', 'em_jornada', 'em_quitacao', 'quitado', 'cancelado');

CREATE TYPE checklist_ator AS ENUM ('trilha', 'incorporadora', 'parceiro');

CREATE TYPE checklist_status AS ENUM ('pendente', 'concluido', 'nao_se_aplica', 'reprovado');

CREATE TYPE checklist_tipo AS ENUM ('documento', 'confirmacao', 'veredito', 'formulario');


-- ---------------------------------------------------------------- negocio

CREATE TABLE negocio (
    id                   uuid            NOT NULL DEFAULT gen_random_uuid(),
    proposta_id          uuid            NOT NULL,
    imovel_id            uuid            NOT NULL,
    empreendimento_id    uuid            NOT NULL,
    incorporadora_id     uuid            NOT NULL,
    parceiro_id          uuid,
    comprador_id         uuid            NOT NULL,
    status               negocio_status  NOT NULL DEFAULT 'em_fechamento',
    token                text            NOT NULL,
    cancelado_motivo     text,
    cancelado_em         timestamptz,
    jornada_inicio       timestamptz,
    cobranca_automatica  boolean         NOT NULL DEFAULT false,
    primeiro_vencimento  date,
    ato_vencimento       date,
    nivel_avisado        integer         NOT NULL DEFAULT 1,
    aviso_assinatura_em  timestamptz,
    aviso_trilha_em      timestamptz,
    do_sistema_antigo    boolean         NOT NULL DEFAULT false,
    created_at           timestamptz     NOT NULL DEFAULT now(),
    updated_at           timestamptz     NOT NULL DEFAULT now(),
    CONSTRAINT negocio_pkey PRIMARY KEY (id),
    CONSTRAINT negocio_proposta_id_key UNIQUE (proposta_id),
    CONSTRAINT negocio_token_key UNIQUE (token),
    CONSTRAINT negocio_proposta_id_fkey FOREIGN KEY (proposta_id) REFERENCES proposta (id) ON DELETE RESTRICT,
    CONSTRAINT negocio_imovel_id_fkey FOREIGN KEY (imovel_id) REFERENCES imovel (id) ON DELETE RESTRICT,
    CONSTRAINT negocio_empreendimento_id_fkey FOREIGN KEY (empreendimento_id) REFERENCES empreendimento (id) ON DELETE RESTRICT,
    CONSTRAINT negocio_incorporadora_id_fkey FOREIGN KEY (incorporadora_id) REFERENCES incorporadora (id) ON DELETE RESTRICT,
    CONSTRAINT negocio_parceiro_id_fkey FOREIGN KEY (parceiro_id) REFERENCES parceiro (id) ON DELETE RESTRICT,
    CONSTRAINT negocio_comprador_id_fkey FOREIGN KEY (comprador_id) REFERENCES comprador (id) ON DELETE RESTRICT
);

CREATE INDEX negocio_incorporadora_idx ON negocio (incorporadora_id);
CREATE INDEX negocio_parceiro_idx ON negocio (parceiro_id);
CREATE INDEX negocio_status_idx ON negocio (status, created_at DESC);
CREATE INDEX negocio_jornada_idx ON negocio (jornada_inicio DESC) WHERE jornada_inicio IS NOT NULL;

COMMENT ON TABLE negocio IS 'Proposta aceita em execução. Os números vivem na proposta; aqui vive o andamento.';
COMMENT ON COLUMN negocio.parceiro_id IS 'Quem vendeu. Nulo = venda direta da Trilha.';
COMMENT ON COLUMN negocio.token IS 'Link permanente do comprador. Aleatório, não adivinhável, sem expiração. Gerado pela API.';
COMMENT ON COLUMN negocio.jornada_inicio IS 'Quando o fechamento terminou e a trilha começou. Os 24 meses contam daqui. Nula = nunca chegou lá.';
COMMENT ON COLUMN negocio.cobranca_automatica IS 'Ligada = o sistema gera as cobranças desta trilha no Asaas. Nasce desligada: cada trilha entra por decisão da Trilha.';
COMMENT ON COLUMN negocio.primeiro_vencimento IS 'Vencimento da 1ª parcela. As seguintes vencem no dia de vencimento dos meses seguintes.';
COMMENT ON COLUMN negocio.do_sistema_antigo IS 'Negócio trazido do sistema antigo (Laravel): nenhum WhatsApp automático sai, e as parcelas podem ser dadas como pagas lá (sem repasse). Decidido 16/nov/2026.';


-- ---------------------------------------------------------------- checklist_modelo

CREATE TABLE checklist_modelo (
    id              uuid            NOT NULL DEFAULT gen_random_uuid(),
    etapa           text            NOT NULL,
    etapa_ordem     integer         NOT NULL,
    ordem           integer         NOT NULL,
    titulo          text            NOT NULL,
    ator            checklist_ator  NOT NULL,
    tipo            checklist_tipo  NOT NULL,
    exige_validade  boolean         NOT NULL DEFAULT false,
    interna         boolean         NOT NULL DEFAULT false,
    pede_conjuge    boolean         NOT NULL DEFAULT false,
    instrucoes      text,
    vendedor        text,
    ativo           boolean         NOT NULL DEFAULT true,
    created_at      timestamptz     NOT NULL DEFAULT now(),
    CONSTRAINT checklist_modelo_pkey PRIMARY KEY (id),
    CONSTRAINT checklist_modelo_vendedor_valido CHECK (vendedor IS NULL OR vendedor IN ('incorporadora', 'proprietario_pf'))
);

CREATE UNIQUE INDEX checklist_modelo_unico ON checklist_modelo (etapa, titulo);

COMMENT ON TABLE checklist_modelo IS 'A receita do fechamento. Copiada para checklist_item quando a proposta é aceita.';
COMMENT ON COLUMN checklist_modelo.instrucoes IS 'Orientação para quem executa a tarefa. Texto simples; quebras de linha e links aparecem na tela.';
COMMENT ON COLUMN checklist_modelo.vendedor IS 'Nulo = vale para todo negócio. Preenchido = só entra quando o vendedor é desse tipo.';


-- ---------------------------------------------------------------- checklist_item

CREATE TABLE checklist_item (
    id                  uuid              NOT NULL DEFAULT gen_random_uuid(),
    negocio_id          uuid              NOT NULL,
    etapa               text              NOT NULL,
    etapa_ordem         integer           NOT NULL,
    ordem               integer           NOT NULL,
    titulo              text              NOT NULL,
    ator                checklist_ator    NOT NULL,
    tipo                checklist_tipo    NOT NULL,
    exige_validade      boolean           NOT NULL DEFAULT false,
    interna             boolean           NOT NULL DEFAULT false,
    pede_conjuge        boolean           NOT NULL DEFAULT false,
    instrucoes          text,
    status              checklist_status  NOT NULL DEFAULT 'pendente',
    dispensa_motivo     text,
    referencia_externa  text,
    observacao          text,
    emitido_em          date,
    valido_ate          date,
    concluido_por       uuid,
    concluido_em        timestamptz,
    created_at          timestamptz       NOT NULL DEFAULT now(),
    updated_at          timestamptz       NOT NULL DEFAULT now(),
    CONSTRAINT checklist_item_pkey PRIMARY KEY (id),
    CONSTRAINT checklist_item_negocio_id_fkey FOREIGN KEY (negocio_id) REFERENCES negocio (id) ON DELETE CASCADE,
    CONSTRAINT checklist_item_concluido_por_fkey FOREIGN KEY (concluido_por) REFERENCES conta (id) ON DELETE SET NULL,
    -- Motivo de dispensa existe exatamente quando a tarefa "não se aplica".
    CONSTRAINT checklist_dispensa_motivo CHECK ((status = 'nao_se_aplica') = (dispensa_motivo IS NOT NULL AND btrim(dispensa_motivo) <> ''))
);

CREATE INDEX checklist_item_negocio_idx ON checklist_item (negocio_id, etapa_ordem, etapa, ordem);
CREATE INDEX checklist_item_pendente_idx ON checklist_item (negocio_id, ator) WHERE status = 'pendente';
CREATE INDEX checklist_item_validade_idx ON checklist_item (valido_ate) WHERE valido_ate IS NOT NULL AND status = 'concluido';

COMMENT ON TABLE checklist_item IS 'As tarefas de um fechamento. Cada ator só escreve nas que são dele.';
COMMENT ON COLUMN checklist_item.dispensa_motivo IS 'Por que a tarefa não se aplica a este negócio. Existe exatamente quando status = nao_se_aplica.';


-- ---------------------------------------------------------------- checklist_arquivo

CREATE TABLE checklist_arquivo (
    id                 uuid         NOT NULL DEFAULT gen_random_uuid(),
    checklist_item_id  uuid         NOT NULL,
    negocio_id         uuid         NOT NULL,
    caminho            text         NOT NULL,
    nome_original      text         NOT NULL,
    tipo_mime          text,
    tamanho_bytes      bigint,
    pessoa             text,
    enviado_por        uuid,
    created_at         timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT checklist_arquivo_pkey PRIMARY KEY (id),
    CONSTRAINT checklist_arquivo_caminho_key UNIQUE (caminho),
    CONSTRAINT checklist_arquivo_checklist_item_id_fkey FOREIGN KEY (checklist_item_id) REFERENCES checklist_item (id) ON DELETE CASCADE,
    CONSTRAINT checklist_arquivo_negocio_id_fkey FOREIGN KEY (negocio_id) REFERENCES negocio (id) ON DELETE CASCADE,
    CONSTRAINT checklist_arquivo_enviado_por_fkey FOREIGN KEY (enviado_por) REFERENCES conta (id) ON DELETE SET NULL,
    CONSTRAINT checklist_arquivo_pessoa_check CHECK (pessoa IN ('comprador', 'conjuge', 'vendedor'))
);

CREATE INDEX checklist_arquivo_item_idx ON checklist_arquivo (checklist_item_id, created_at);
CREATE INDEX checklist_arquivo_negocio_idx ON checklist_arquivo (negocio_id);

COMMENT ON TABLE checklist_arquivo IS 'Arquivos anexados às tarefas do fechamento. O conteúdo mora no storage (bucket privado).';


-- ---------------------------------------------------------------- ficha_qualificacao

CREATE TABLE ficha_qualificacao (
    negocio_id          uuid         NOT NULL,
    nome                text         NOT NULL,
    email               text         NOT NULL,
    telefone            text         NOT NULL,
    cpf                 text         NOT NULL,
    rg                  text         NOT NULL,
    rg_emissor          text         NOT NULL,
    endereco            text         NOT NULL,
    profissao           text         NOT NULL,
    estado_civil        text         NOT NULL,
    regime_bens         text,
    conjuge_nome        text,
    conjuge_email       text,
    conjuge_telefone    text,
    conjuge_cpf         text,
    conjuge_rg          text,
    conjuge_rg_emissor  text,
    conjuge_endereco    text,
    conjuge_profissao   text,
    preenchida_por      uuid,
    created_at          timestamptz  NOT NULL DEFAULT now(),
    updated_at          timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ficha_qualificacao_pkey PRIMARY KEY (negocio_id),
    CONSTRAINT ficha_qualificacao_negocio_id_fkey FOREIGN KEY (negocio_id) REFERENCES negocio (id) ON DELETE CASCADE,
    CONSTRAINT ficha_qualificacao_preenchida_por_fkey FOREIGN KEY (preenchida_por) REFERENCES conta (id) ON DELETE SET NULL,
    CONSTRAINT ficha_qualificacao_estado_civil_check CHECK (estado_civil IN ('solteiro', 'casado', 'uniao_estavel', 'divorciado', 'viuvo')),
    CONSTRAINT ficha_qualificacao_regime_bens_check CHECK (regime_bens IN ('comunhao_parcial', 'comunhao_universal', 'separacao_total', 'separacao_obrigatoria', 'participacao_final')),
    -- Casado ou união estável: cônjuge e regime completos. Fora disso: nada de cônjuge.
    CONSTRAINT ficha_conjuge CHECK (
        CASE
            WHEN estado_civil IN ('casado', 'uniao_estavel') THEN
                num_nulls(regime_bens, conjuge_nome, conjuge_email, conjuge_telefone, conjuge_cpf, conjuge_rg, conjuge_rg_emissor, conjuge_endereco, conjuge_profissao) = 0
            ELSE
                num_nonnulls(regime_bens, conjuge_nome, conjuge_email, conjuge_telefone, conjuge_cpf, conjuge_rg, conjuge_rg_emissor, conjuge_endereco, conjuge_profissao) = 0
        END)
);

COMMENT ON TABLE ficha_qualificacao IS 'Dados do comprador (e do cônjuge, se casado) para o contrato. Uma por negócio. A incorporadora não lê.';


-- ---------------------------------------------------------------- ficha_vendedor

CREATE TABLE ficha_vendedor (
    negocio_id         uuid         NOT NULL,
    nome               text         NOT NULL,
    email              text         NOT NULL,
    telefone           text         NOT NULL,
    cpf                text         NOT NULL,
    rg                 text,
    endereco           text,
    profissao          text,
    estado_civil       text         NOT NULL,
    conjuge_nome       text,
    conjuge_email      text,
    conjuge_telefone   text,
    conjuge_cpf        text,
    conjuge_rg         text,
    conjuge_endereco   text,
    conjuge_profissao  text,
    banco              text,
    agencia            text,
    conta_numero       text,
    chave_pix          text,
    preenchida_por     uuid,
    created_at         timestamptz  NOT NULL DEFAULT now(),
    updated_at         timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ficha_vendedor_pkey PRIMARY KEY (negocio_id),
    CONSTRAINT ficha_vendedor_negocio_id_fkey FOREIGN KEY (negocio_id) REFERENCES negocio (id) ON DELETE CASCADE,
    CONSTRAINT ficha_vendedor_preenchida_por_fkey FOREIGN KEY (preenchida_por) REFERENCES conta (id) ON DELETE SET NULL,
    CONSTRAINT ficha_vendedor_estado_civil_check CHECK (estado_civil IN ('solteiro', 'casado', 'uniao_estavel', 'divorciado', 'viuvo')),
    -- Casado ou união estável: nome, e-mail, telefone e CPF do cônjuge obrigatórios. Fora disso: nada de cônjuge.
    CONSTRAINT ficha_vendedor_conjuge CHECK (
        CASE
            WHEN estado_civil IN ('casado', 'uniao_estavel') THEN
                num_nulls(conjuge_nome, conjuge_email, conjuge_telefone, conjuge_cpf) = 0
            ELSE
                num_nonnulls(conjuge_nome, conjuge_email, conjuge_telefone, conjuge_cpf, conjuge_rg, conjuge_endereco, conjuge_profissao) = 0
        END)
);

COMMENT ON TABLE ficha_vendedor IS 'Dados do proprietário PF (e do cônjuge) para o contrato. Uma por negócio. O corretor não lê.';
