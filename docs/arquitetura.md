# Arquitetura do YIPE

Monorepo com três partes independentes, cada uma com seu build, seus testes e seu CI.

```
yipe-personal-finance/
├── backend/    API REST + regras de negócio + banco (Spring Boot)
├── frontend/   Interface web e do app, mobile-first (React + Ionic)
├── mobile/     App Android que empacota o frontend (Capacitor)
├── docs/       Documentação (este arquivo, mobile.md, importacao.md...)
└── Makefile    Comandos de todas as partes (`make` lista)
```

```
 Celular (APK)                         PC / servidor
┌──────────────────────┐              ┌───────────────────────────────┐
│ mobile/ (Capacitor)  │   HTTPS      │ backend/ (Spring Boot)        │
│  └ frontend/dist ────┼── /api/v1 ──▶│  API REST → services → H2/PG  │
└──────────────────────┘  (Tailscale) │                               │
 Navegador ─────────────── /api/v1 ──▶│  serve também frontend/dist   │
                                      └───────────────────────────────┘
```

O frontend é **um só** para o navegador e para o app. No app, ele roda de dentro do APK (abre instantâneo,
mesmo com rede ruim) e só os dados trafegam. No navegador, o backend serve o build do frontend.

---

## Tecnologias

### backend/

| Item | Escolha | Por quê |
|---|---|---|
| Linguagem | **Java 21** | LTS; o projeto já é Java |
| Framework | **Spring Boot 3.4** (Web MVC) | Já em uso; maduro para REST |
| Persistência | **Spring Data JPA + Hibernate**, **Flyway** | Migrations versionadas (`V{n}__*.sql`, nunca editar as antigas) |
| Banco | **H2 em arquivo** (padrão, `./data`) / **PostgreSQL** (perfil `prod`) | Uso pessoal sem instalar nada; Postgres se for para um servidor |
| Segurança | **Spring Security**: **token Bearer** na API; HTTP Basic só na documentação (`/swagger-ui.html`) e no console do H2 (dev) | Ver "Autenticação" abaixo |
| Contrato da API | **springdoc-openapi** (OpenAPI 3) | Documenta a API e gera os tipos TypeScript do frontend |
| Mapeamento | **MapStruct** | Entidade ↔ DTO sem código manual |
| Testes | **JUnit 5, Mockito, AssertJ**, `@DataJpaTest` / `@WebMvcTest` | Já em uso (230 testes) |
| Build | **Maven** (`backend/pom.xml`) | |

Pacotes (`com.yipe.finance`): `entity`, `repository`, `service`, `importer` (OFX/CSV), `config`, `exception` e,
para a API nova, **`api`** (controllers REST) + **`api.dto`**. As telas Thymeleaf (`controller/`, `templates/`) foram
removidas na etapa 5.

### frontend/

| Item | Escolha | Por quê |
|---|---|---|
| Linguagem | **TypeScript 5.9** (strict) | A 7.0 (compilador em Go) ainda tem ferramentas se adaptando |
| UI | **React 19** + **Ionic 9** (modo `md`) | Componentes com comportamento de app: abas, folhas (modal sheet), listas com deslizar, puxar p/ atualizar; feito para Capacitor |
| Navegação | **React Router 6.30** via `@ionic/react-router` | Versão exigida pelo Ionic 9 |
| Dados do servidor | **TanStack Query 5** | Cache, loading/erro, recarregar ao voltar para o app |
| Build/dev | **Vite 8** | Dev server com proxy `/api` → `:8080` |
| Ícones | **Ionicons 8** | Padrão do Ionic |
| Testes | **Vitest 5** (jsdom) para lógica, cliente HTTP e renderização simples; **Playwright 1.63** (`e2e/`) para interações | No jsdom o Ionic não recebe props/eventos do React de forma confiável: formulários são testados no navegador real, com a API simulada por `page.route` |
| Formatação | `Intl.NumberFormat('pt-BR')` / `Intl.DateTimeFormat` | R$ 1.234,56 e datas BR sem biblioteca |
| A definir na etapa 3 | formulários (**react-hook-form + zod**), gráficos (**Chart.js 4**) | Escolhidos quando a primeira tela precisar |

Estrutura: `src/pages` (uma por tela), `src/components`, `src/api` (cliente HTTP, hooks do TanStack Query,
tipos gerados), `src/lib` (dinheiro, datas, regras de lançamento), `src/auth`, `src/theme` (tokens do
`DESIGN.md` aplicados ao Ionic + estilos das telas), `e2e/` (Playwright).

**Onde o frontend roda:** o backend serve o build em **`/app`** (`SpaController`; o `pom.xml` copia
`frontend/dist` para o jar quando ele existe, e `make run`/`make backend-build` geram o build se houver Node).
`/` redireciona para `/app/`. No celular, o mesmo build vai dentro do APK.

> **npm:** use `npm ci` (funciona com o npm 10 do Node 22). Para *adicionar* dependências use npm 11+
> (`npx npm@11 install <pacote>`): o npm 10 tem um bug com dependências opcionais do Vite 8.

### mobile/

| Item | Escolha | Por quê |
|---|---|---|
| Casca nativa | **Capacitor 8** (Android) | Reaproveita o frontend; APK sem Android Studio (build no GitHub Actions) |
| Telas | `frontend/dist` copiado para `www/app` (`scripts/copy-web.mjs`); `www/index.html` só redireciona para `/app/index.html` | Mesmo build do navegador, app instantâneo |
| Servidor | Escolhido na tela "Conectar ao servidor" do frontend (só aparece com `window.Capacitor`) | Chamadas vão para `<servidor>/api/v1`, com CORS |
| Plugins | `@capacitor/app` (botão voltar), `@capacitor/local-notifications` (avisos de vencimento), **ShareTarget** (plugin próprio em `MainActivity`/`ShareTargetPlugin.java`: recebe OFX/CSV compartilhado) | URL do servidor e token ficam no `localStorage` da origem `https://localhost` do app |
| Biometria | Adiada | Exigiria plugin de terceiros e protege pouco aqui: o servidor só é alcançável pela sua rede Tailscale e o token pode ser revogado (Sair / trocar senha). Reavaliar se o app for usado fora do celular pessoal |
| Distribuição | APK em GitHub Releases, assinado pelos secrets `YIPE_KEYSTORE_*` | Ver `docs/mobile.md` |

---

## Decisões da API (`/api/v1`)

- **JSON em inglês, camelCase** (as entidades seguem em português, como hoje; o MapStruct converte).
- **Dinheiro como string decimal** (`"1234.56"`): evita erro de ponto flutuante do JavaScript.
  O frontend formata com `Intl.NumberFormat`.
- **Datas ISO** (`"2026-03-10"`).
- **Erros no formato Problem Details (RFC 9457)**, já suportado pelo Spring: `{ "status", "title", "detail" }`.
- **Versão no caminho** (`/api/v1`): o app instalado no celular pode ficar uma versão atrás do servidor.

### Rotas (detalhes e exemplos em `/swagger-ui.html`, depois do login nas telas)

| Área | Rotas |
|---|---|
| Autenticação | `POST /auth/login` → `{token}` · `POST /auth/logout` · `GET /auth/me` |
| Lançamentos | `GET /transactions?year&month&from&to&type&category&account&q&page&size` · `POST /transactions` (com `recurrence` para parcelas/repetição) · `GET/PUT/DELETE /transactions/{id}` · `POST /transactions/bulk-update` |
| Dashboard | `GET /dashboard?year&month` (saldo, hoje, totais do mês, por dia, por categoria, fluxos, ano) |
| Faturas | `GET /cards/{card}/invoices` · `GET /cards/{card}/invoices/{yyyy-MM}` · `POST /cards/{card}/invoices/{yyyy-MM}/payments` |
| Orçamento | `GET /budget?year&month` (usa a configuração salva; parâmetros opcionais a substituem na consulta) · `GET/PUT /budget/settings` (tabela `orcamento_config`, V7) |
| Parcelas | `GET /transactions/{id}/installments` · `POST /transactions/{id}/installments/restructure` |
| Backup | `GET /export` (CSV) · `POST /backup/restore` (multipart `file`; ignora o que já existe) |
| Cadastros | `GET/POST /accounts`, `PUT/DELETE /accounts/{name}` (idem `/cards`, `/categories`) · `/salaries` CRUD por id · `GET /meta` |
| Importação | `POST /imports` (multipart: `file`, `account`) → prévia · `GET /imports/{id}` · `POST /imports/{id}/confirm` · `GET /export` (backup CSV) |

### Contrato com o frontend

- A especificação fica versionada em `frontend/src/api/openapi.json` e os tipos TypeScript em
  `frontend/src/api/schema.d.ts` (gerados por **openapi-typescript**).
- Mudou a API? Rode **`make api-types`**. Um teste do backend (`ApiIntegrationTest.committedSpecIsUpToDate`)
  falha se o arquivo versionado estiver diferente da API real.
- Nas respostas todo campo é obrigatório; campos que podem ser nulos usam `@Schema(nullable = true)` e viram
  `T | null` no TypeScript. Dinheiro sai sempre com 2 casas (`"0.00"`).
- Configuração do springdoc em `backend/src/main/resources/springdoc.properties` (OpenAPI 3.0).
- **springdoc 2.8.8**: a 2.8.9+ exige Spring Boot 3.5. Atualize os dois juntos.

### Autenticação

- `POST /api/v1/auth/login` com usuário/senha devolve um **token opaco** aleatório (256 bits).
- O backend guarda só o **hash SHA-256** do token (tabela `api_tokens`, migration V6: dispositivo, criado em,
  último uso). Revogar = apagar a linha. Cada token guarda também um BCrypt das credenciais: se `YIPE_USER`
  ou `YIPE_PASSWORD` mudarem, os tokens antigos são apagados na inicialização.
- O frontend envia `Authorization: Bearer <token>`. No app, o token fica no `@capacitor/preferences`;
  no navegador, no `localStorage`.
- **CORS** liberado só para a origem do app (`https://localhost`) e para o Vite em dev (`http://localhost:5173`).
- Não há mais login por sessão nem cookies. A documentação da API (`/swagger-ui.html`, `/v3/api-docs`) pede o
  usuário/senha do YIPE por HTTP Basic. Endereços das telas antigas (`/dashboard`, `/statement`…) redirecionam
  para as telas novas (`WebConfig.LEGACY`).

---

## Etapas da migração

O app continua utilizável o tempo todo; cada etapa é um PR.

| # | Etapa | Estado |
|---|---|---|
| 1 | Monorepo `backend/ frontend/ mobile/ docs/`, Makefile, CI por parte, esqueleto do frontend com a navegação final | ✅ |
| 2 | API REST `/api/v1` (lançamentos, extrato, dashboard, faturas, orçamento, cadastros, importação) + token + OpenAPI + CORS | ✅ |
| 3 | Telas novas: Login, Lançar, Início, Extrato, Faturas, Importar, Orçamento, Configurações, Mais (com backup CSV) | ✅ |
| 4 | App empacota o frontend; tela de conexão no frontend; "Compartilhar → YIPE" (OFX/CSV); avisos de vencimento de fatura. Biometria adiada (ver abaixo) | ✅ |
| 5 | Thymeleaf/HTMX/Bootstrap removidos; backend serve só a API e o `/app`; funções que só existiam nas telas antigas migradas (restaurar backup, alterar em massa, reestruturar parcelas, relatórios); endereços antigos redirecionam | ✅ |

Rota nova da API nesta etapa: `GET /api/v1/invoices/upcoming` (faturas a pagar de todos os cartões).

### Princípios do redesign (etapa 3)

Base: `PRODUCT.md` e `DESIGN.md` (escuro, técnico, "olhada de 30 segundos").

- **Abas no rodapé** (Início, Extrato, **+**, Faturas, Mais): tudo ao alcance do polegar.
- **Listas agrupadas por dia** em vez de tabelas; valores alinhados à direita, verde/vermelho só para dinheiro.
- **Formulários em folha** que sobe de baixo; teclado numérico para valores; última conta/categoria lembradas.
- **Alvos de toque ≥ 44 px**, nada de hover como única pista.
- **Puxar para atualizar** e estados de carregando/vazio/erro em toda tela.
- No desktop, o mesmo app com largura máxima e conteúdo centralizado (sem layout separado).
