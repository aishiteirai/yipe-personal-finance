-- Configuração do orçamento 50/30/20 (uma linha só, id = 1). Antes era escolhida a cada visita e se perdia.
CREATE TABLE orcamento_config (
    id                       BIGINT       PRIMARY KEY,
    pct_necessidades         INTEGER      NOT NULL,
    pct_desejos              INTEGER      NOT NULL,
    pct_investimentos        INTEGER      NOT NULL,
    -- Renda usada como base; nula = usa a renda real do mês (ou a prevista pelos salários).
    renda_base               DECIMAL(12,2),
    -- Nomes de categoria separados por quebra de linha.
    categorias_necessidades  VARCHAR(2000) NOT NULL,
    categorias_desejos       VARCHAR(2000) NOT NULL
);
