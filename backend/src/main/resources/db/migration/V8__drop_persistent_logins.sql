-- O login por sessão das telas antigas (com "lembrar de mim") foi removido na etapa 5:
-- o app e o frontend usam token (api_tokens, V6). Esta tabela deixou de ser usada.
DROP TABLE IF EXISTS persistent_logins;
