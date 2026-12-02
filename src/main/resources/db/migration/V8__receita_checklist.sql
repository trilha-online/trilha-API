-- A receita do checklist do fechamento: as tarefas que todo negócio ganha
-- quando a proposta é aceita (a comum + a do tipo de vendedor).
--
-- Trazida do Supabase de produção em 02/dez/2026 (consulta de leitura em
-- checklist_modelo, exportada em CSV pelo Matheus). É configuração, não dado
-- de cliente: por isso vem pelo Flyway, igual nos bancos de teste e produção.
--
-- "on conflict do nothing": se a receita já tiver sido trazida por outro
-- caminho (ex.: a migração de dados da virada), esta não duplica nem sobrescreve.
-- Mudanças futuras na receita entram em arquivos novos, nunca editando este.

INSERT INTO checklist_modelo
    (etapa, etapa_ordem, ordem, titulo, ator, tipo, exige_validade, interna, pede_conjuge,
     instrucoes,
     vendedor, ativo)
VALUES
    ('Documentação do comprador', 1, 0, 'Dados do comprador', 'parceiro', 'formulario', false, false, false,
     'Dados pessoais do comprador — e do cônjuge, se for casado(a) ou viver em união estável. Usados no contrato.',
     NULL, true),
    ('Documentação do comprador', 1, 1, 'Documento com foto', 'parceiro', 'documento', false, false, true,
     'RG ou CNH. Se o comprador for casado(a) ou viver em união estável, anexe também o do cônjuge.',
     NULL, true),
    ('Documentação do comprador', 1, 2, 'Comprovante de endereço', 'parceiro', 'documento', false, false, false,
     NULL,
     NULL, true),
    ('Documentação do comprador', 1, 4, 'Comprovante de estado civil', 'parceiro', 'documento', false, false, false,
     NULL,
     NULL, true),
    ('Documentação do comprador', 1, 5, 'Comprovante de renda', 'parceiro', 'documento', false, false, true,
     'Aceitos conforme a fonte de renda:

• CLT / assalariado: holerites (normalmente os 3 últimos), carteira de trabalho (física ou digital) e extratos bancários compatíveis com a renda.
• Autônomo / profissional liberal: extratos bancários dos últimos 6 meses e declaração de Imposto de Renda.
• Empresário / PJ: pró-labore, extratos bancários da PJ e/ou PF e declaração de Imposto de Renda.
• Aposentado / pensionista: extrato do benefício (INSS ou órgão pagador) e extratos bancários.

Se o comprador for casado(a) ou viver em união estável, anexe também os do cônjuge.',
     NULL, true),
    ('Documentação do comprador', 1, 6, 'Extrato do Banco Central', 'parceiro', 'documento', false, false, true,
     'Relatório de Empréstimos e Financiamentos (SCR). É emitido no Registrato do Banco Central, com o login Gov.br:
https://www.bcb.gov.br/meubc/registrato

Se o comprador for casado(a) ou viver em união estável, anexe também o do cônjuge.',
     NULL, true),
    ('Documentação do comprador', 1, 7, 'Simulação de financiamento e aprovação de crédito', 'parceiro', 'documento', false, false, false,
     'Simulação feita no banco em que o comprador pretende financiar o saldo no fim da Trilha, com as condições aproximadas de pagamento. Se já houver aprovação de crédito, anexe também. Aceita PDF, JPG ou PNG, mais de um arquivo.',
     NULL, true),
    ('Documentação do imóvel', 1, 1, 'Matrícula atualizada com negativa de ônus', 'incorporadora', 'documento', true, false, false,
     NULL,
     NULL, true),
    ('Documentação do imóvel', 1, 2, 'Negativa de IPTU', 'incorporadora', 'documento', true, false, false,
     NULL,
     NULL, true),
    ('Documentação do imóvel', 1, 3, 'Negativa de água e esgoto', 'incorporadora', 'documento', true, false, false,
     NULL,
     NULL, true),
    ('Documentação do imóvel', 1, 4, 'Negativa de condomínio', 'incorporadora', 'documento', true, false, false,
     NULL,
     NULL, true),
    ('Documentação do vendedor', 1, 1, 'Dados do vendedor', 'incorporadora', 'formulario', false, false, false,
     'Confira os dados pessoais e bancários do vendedor. Se for casado(a) ou viver em união estável, preencha também os dados do cônjuge.',
     'proprietario_pf', true),
    ('Documentação do vendedor', 1, 2, 'Documento com foto', 'incorporadora', 'documento', false, false, true,
     'RG ou CNH. Se houver cônjuge, anexe também o dele(a).',
     'proprietario_pf', true),
    ('Documentação do vendedor', 1, 3, 'Comprovante de endereço', 'incorporadora', 'documento', false, false, false,
     NULL,
     'proprietario_pf', true),
    ('Documentação do vendedor', 1, 4, 'Comprovante de estado civil', 'incorporadora', 'documento', false, false, false,
     NULL,
     'proprietario_pf', true),
    ('Verificação de crédito', 1, 1, 'Análise de crédito do comprador', 'trilha', 'veredito', false, true, false,
     NULL,
     NULL, true),
    ('Vistoria', 1, 1, 'Solicitar vistoria', 'trilha', 'confirmacao', false, false, false,
     NULL,
     NULL, true),
    ('Vistoria', 1, 2, 'Vistoria concluída', 'trilha', 'confirmacao', false, false, false,
     NULL,
     NULL, true),
    ('Contrato', 2, 1, 'Redigir contrato', 'trilha', 'confirmacao', false, false, false,
     NULL,
     NULL, true),
    ('Contrato', 2, 2, 'Enviar para assinatura', 'trilha', 'confirmacao', false, false, false,
     NULL,
     NULL, true),
    ('Contrato', 2, 3, 'Contrato assinado por todos', 'trilha', 'documento', false, false, false,
     NULL,
     NULL, true),
    ('Pagamentos', 3, 1, 'Gerar seguro incêndio', 'trilha', 'confirmacao', false, false, false,
     NULL,
     NULL, true),
    ('Pagamentos', 3, 2, 'Gerar cobrança de vistoria e seguro', 'trilha', 'confirmacao', false, false, false,
     NULL,
     NULL, true),
    ('Pagamentos', 3, 3, 'Pagamento identificado', 'trilha', 'confirmacao', false, false, false,
     NULL,
     NULL, true),
    ('Entrega de chaves', 4, 1, 'Liberar entrega de chaves', 'trilha', 'confirmacao', false, false, false,
     NULL,
     NULL, true)
ON CONFLICT (etapa, titulo) DO NOTHING;
