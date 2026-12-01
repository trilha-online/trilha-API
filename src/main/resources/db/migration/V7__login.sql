-- ============================================================================
-- V7 · Login
--
-- No Supabase, e-mail e senha moravam no auth.users (Supabase Auth). Aqui o
-- login passa a morar na própria conta:
--   · conta.email vira o e-mail de login, único sem diferenciar maiúsculas;
--   · conta.senha_hash guarda a senha em bcrypt — o mesmo formato do
--     Supabase, então as senhas atuais vêm na migração e ninguém precisa
--     redefinir.
-- No painel, a conta nasce com o mesmo e-mail do auth.users. Na migração de
-- dados, quem tiver e-mail diferente entre os dois aparece num relatório
-- antes da virada, e vale o do auth.users (é o que a pessoa usa para entrar).
--
-- E a tabela redefinicao_senha ("Esqueci minha senha"), igual à do Supabase.
-- ============================================================================


ALTER TABLE conta ADD COLUMN senha_hash text;
ALTER TABLE conta ADD COLUMN senha_alterada_em timestamptz;

-- Dois logins com o mesmo e-mail (Ana@x.com e ana@x.com) seriam a mesma
-- pessoa para quem digita: o banco não deixa existir.
CREATE UNIQUE INDEX conta_email_login_unico ON conta (lower(email)) WHERE email IS NOT NULL;

COMMENT ON COLUMN conta.email IS 'E-mail de login. Único, sem diferenciar maiúsculas.';
COMMENT ON COLUMN conta.senha_hash IS 'Senha em bcrypt. Nula = a pessoa ainda não definiu senha (convite em aberto). Nunca sai pela API.';
COMMENT ON COLUMN conta.senha_alterada_em IS 'Última troca de senha. Tokens emitidos antes disso deixam de valer.';


-- ---------------------------------------------------------------- redefinicao_senha

CREATE TABLE redefinicao_senha (
    id          uuid         NOT NULL DEFAULT gen_random_uuid(),
    conta_id    uuid         NOT NULL,
    -- Só o hash do token fica no banco: quem ler a tabela não consegue usar o link.
    token_hash  text         NOT NULL,
    expira_em   timestamptz  NOT NULL,
    usado_em    timestamptz,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT redefinicao_senha_pkey PRIMARY KEY (id),
    CONSTRAINT redefinicao_senha_token_hash_key UNIQUE (token_hash),
    CONSTRAINT redefinicao_senha_conta_id_fkey FOREIGN KEY (conta_id) REFERENCES conta (id) ON DELETE CASCADE
);

CREATE INDEX redefinicao_senha_conta_idx ON redefinicao_senha (conta_id, created_at DESC);

COMMENT ON TABLE redefinicao_senha IS 'Pedidos de senha nova ("Esqueci minha senha"). Guarda só o hash do token. Vale uma vez, por pouco tempo, e só o pedido mais recente da conta.';
