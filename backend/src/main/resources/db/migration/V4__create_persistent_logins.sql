-- Tokens do "manter conectado" (Spring Security PersistentTokenBasedRememberMeServices).
-- Ficam no banco para que o login do app no celular sobreviva a reinícios do servidor.
CREATE TABLE persistent_logins (
    username  VARCHAR(64) NOT NULL,
    series    VARCHAR(64) PRIMARY KEY,
    token     VARCHAR(64) NOT NULL,
    last_used TIMESTAMP   NOT NULL
);
