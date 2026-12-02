-- Identificador da transação no banco de origem (FITID do OFX, "Identificador" do Nubank, REFERENCE_ID do Mercado Pago).
-- Usado para nunca importar a mesma transação duas vezes.
ALTER TABLE transacoes ADD COLUMN id_externo VARCHAR(100);
CREATE INDEX idx_transacoes_conta_id_externo ON transacoes (conta, id_externo);
