# YIPE — visão geral

App pessoal de finanças (um usuário). Português no app; código e API em inglês, entidades em português.

- **Arquitetura, tecnologias e decisões:** [`arquitetura.md`](arquitetura.md)
- **App Android, Tailscale, APK:** [`mobile.md`](mobile.md)
- **Importar extratos (Itaú, Nubank, Mercado Pago):** [`importacao.md`](importacao.md)
- **Identidade visual e produto:** [`../DESIGN.md`](../DESIGN.md), [`../PRODUCT.md`](../PRODUCT.md)
- **API:** `/swagger-ui.html` no servidor (usuário e senha do YIPE)

## Telas (`/app` e app Android)

| Tela | O que faz |
|---|---|
| Início | Saldo geral, gastos de hoje, resumo do mês, para onde foi o dinheiro, próximos vencimentos, últimos lançamentos |
| Lançar (+) | Lançamento rápido; crédito parcelado; lembra conta e categoria por tipo |
| Extrato | Por dia, busca em todos os meses, editar/excluir, selecionar vários e alterar conta/categoria, ajustar parcelas |
| Faturas | Por cartão e mês de vencimento: fechamento, vencimento, status, compras, pagar |
| Mais → Relatórios | Gasto por dia, ano mês a mês, categorias do ano, de onde saiu o dinheiro |
| Mais → Orçamento | 50/30/20 com configuração salva (porcentagens, renda base, categorias por grupo) |
| Mais → Importar extrato | OFX/CSV com revisão linha a linha e sem duplicar |
| Mais → Contas, cartões e categorias | Cadastros e salários; renomear atualiza os lançamentos |
| Mais → Backup | Baixar e restaurar CSV |

## Rodando

```bash
make run    # servidor com banco em ./data (YIPE_USER / YIPE_PASSWORD)
make dev    # modo desenvolvimento (banco em memória + dados de exemplo)
make test   # testes de backend e frontend
```

Histórico: o app começou em Python/Streamlit, foi migrado para Spring Boot com telas Thymeleaf e, entre as etapas
1 e 5 (`arquitetura.md`), virou API + React/Ionic + app Android.
