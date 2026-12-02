# Importar extratos de banco

Substitui o Open Finance: você baixa o extrato/fatura no app ou internet banking e envia ao YIPE em
**Mais → Importar extrato do banco** (no app ou em `/app`), ou com **Compartilhar → YIPE** no Android.
Nada é salvo antes da tela de revisão.

## Formatos aceitos

| Banco | Arquivo | Observações |
|---|---|---|
| Itaú | OFX da conta (e do cartão, se disponível) | OFX 1.x SGML em Windows-1252 é suportado |
| Nubank | OFX ou CSV da conta; CSV da fatura | CSV da conta: `Data,Valor,Identificador,Descrição`; fatura: `date,title,amount` |
| Mercado Pago | CSV do extrato | O bloco de resumo de saldos antes do cabeçalho é ignorado; separador `;` e números `1.234,56` |
| Outros | OFX, ou CSV com colunas de data, descrição e valor | As colunas são encontradas pelo nome (há sinônimos em `CsvStatementParser`) |

XLSX e PDF ainda não são lidos.

## Como cada linha é classificada

Conta bancária:
- saída → **Débito/Pix** (ou **VR** se a conta for do tipo VR)
- saída com "fatura"/"pagamento de cartão" → **Pagamento de Fatura** (não conta como gasto)
- saída com "aplicação", "RDB", "CDB", "caixinha"... → **Investimento**
- entrada com "resgate" → **Ajuste Entrada** (volta ao saldo sem contar como receita)
- demais entradas → **Entrada**

Cartão de crédito (o sinal é normalizado: alguns bancos exportam compras positivas, outros negativas):
- compra → **Crédito**; parcelas "Parcela 2/6" ou "LOJA 02/06" são reconhecidas
- "Pagamento recebido" → **não importado** (registre o pagamento pela conta que pagou ou pelo botão "Pagar fatura")
- estorno/crédito → **Crédito negativo**, que abate da fatura e dos gastos

Tudo pode ser trocado na revisão antes de salvar.

## Categorias

1. **Histórico**: o mesmo estabelecimento/pessoa recebe a categoria usada da última vez (últimos 2 anos).
   Corrigir a categoria na revisão ou no Extrato ensina as próximas importações.
2. **Palavras-chave** (`CategorySuggester`): iFood → Alimentação, Uber → Transporte, Netflix → Lazer...
   aplicadas só se existir uma categoria com aquele nome.

## Duplicatas

- Com ID do banco (FITID do OFX, `Identificador` do Nubank, `REFERENCE_ID` do Mercado Pago): nunca importa o mesmo ID
  duas vezes na mesma conta (coluna `transacoes.id_externo`, migration V5).
- Sem ID (ex.: fatura CSV do Nubank): compara data + descrição + valor, mantendo compras idênticas legítimas.
- Pode reenviar o mesmo arquivo ou arquivos com períodos sobrepostos à vontade.
