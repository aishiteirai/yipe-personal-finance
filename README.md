# YIPE — Controle Financeiro Pessoal

App pessoal de finanças: lançamentos, extrato, faturas de cartão, orçamento e importação de extratos
(Itaú, Nubank, Mercado Pago) — sem Open Finance. Roda no seu PC e é acessado pelo navegador ou pelo app Android.

| Parte | Pasta | Tecnologia |
|---|---|---|
| Backend (API + banco) | [`backend/`](backend) | Java 21, Spring Boot 3, JPA, Flyway, H2/PostgreSQL |
| Frontend (telas) | [`frontend/`](frontend) | React 19, Ionic 9, TypeScript, Vite |
| App Android | [`mobile/`](mobile) | Capacitor 8 |

Detalhes e decisões: [`docs/arquitetura.md`](docs/arquitetura.md).

## Começando

Requisitos: Java 21, Maven, Node 22+.

```bash
make              # lista os comandos
make run          # backend com banco persistente em ./data (defina YIPE_USER e YIPE_PASSWORD)
make dev          # backend em modo dev (banco em memória + dados de exemplo)
make test         # testes de todas as partes
```

**Telas novas (mobile-first):** com o backend rodando, abra **`/app`** (ex.: `http://localhost:8080/app`, ou
`https://SEU-PC.ts.net/app` no celular). Já tem todas as telas do dia a dia (Início, Lançar, Extrato, Faturas, Importar, Orçamento, Configurações); a versão antiga segue em `/dashboard`.
O `make run` inclui as telas novas automaticamente se o Node estiver instalado.

Desenvolvendo o frontend:

```bash
make frontend-install
make frontend-dev   # http://localhost:5173/app/, usando o backend em :8080
make frontend-test  # typecheck + Vitest
npm --prefix frontend run e2e   # Playwright (navegador real, API simulada)
```

## Documentação

- [`docs/arquitetura.md`](docs/arquitetura.md): estrutura, tecnologias, etapas da migração
- [`docs/mobile.md`](docs/mobile.md): app Android, Tailscale, gerar/instalar o APK
- [`docs/importacao.md`](docs/importacao.md): importar extratos de banco
- [`DESIGN.md`](DESIGN.md) / [`PRODUCT.md`](PRODUCT.md): identidade visual e princípios do produto
