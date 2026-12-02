# YIPE Personal Finances — Session Memory

## Identity
Personal finance app, single-user. Monorepo: REST API (Spring Boot) + SPA (React/Ionic) + Android app (Capacitor). The old Thymeleaf UI was removed (stage 5).
Architecture, tech choices and migration stages: `docs/arquitetura.md` (read it before structural changes).

## Layout
- `backend/` — Java 21 | Spring Boot 3.4 | Maven | JPA/Hibernate | Flyway | H2 file (default) / PostgreSQL (prod) | Spring Security | MapStruct | JUnit 5 + Mockito + AssertJ.
  Package `com.yipe.finance`: api/ (REST controllers) + api/dto/ · entity/ repository/ service/ importer/ security/ config/ exception/. No server-side views: everything is `/api/v1` + the SPA at `/app`.
- `frontend/` — React 19 | Ionic 9 (mode md) | React Router 6.30 | TanStack Query 5 | TypeScript 5.9 strict | Vite 8 | Vitest 5 + Testing Library. Mobile-first; tokens from DESIGN.md in `src/theme/variables.css`.
- `mobile/` — Capacitor 8 Android app that bundles `frontend/dist` into `www/app` (`npm run sync`); talks to `<server>/api/v1`. APK built by `.github/workflows/android-apk.yml` (see `docs/mobile.md`).
- `docs/` — documentation.

## Commands (run from repo root; `make` lists all)
- `make run` — backend with persistent H2 in `./data` (`YIPE_DATA_DIR`), creds `YIPE_USER`/`YIPE_PASSWORD`
- `make dev` — backend dev profile (in-memory + sample data)
- `make backend-test` / `mvn -q -f backend/pom.xml test`
- `make frontend-dev` (Vite :5173/app/, proxies /api → :8080) / `make frontend-test` (typecheck + vitest) / `make frontend-build` / `npm --prefix frontend run e2e` (Playwright, mocked API in `e2e/api-mock.ts`)
- `make mobile-sync` — builds the frontend and copies it into the Android project
- `make api-types` — regenerate `frontend/src/api/openapi.json` + `schema.d.ts` from the running API
- Frontend deps: `npm ci` works on npm 10; to add packages use npm 11 (`npx npm@11 install ...`) — npm 10 crashes on Vite 8 optional peers

## Agents
- `@yipe-scaffold create module "name"` — full CRUD module
- `@yipe-test-gen for ClassName` — tests (unit + slice + integration)
- `@yipe-fix <description>` — fix bugs from development.md roadmap

## Common Gotchas
- MapStruct: `componentModel = "spring"` in `@Mapper`, constructor-inject the mapper
- Flyway: never modify existing migrations, create V{next}. Sample data lives in `db/dev-seed` (dev profile only)
- Bank statement import (OFX/CSV: Itaú, Nubank, Mercado Pago): `importer/` parses, `StatementImportService` classifies/dedups (`id_externo`, V5), `CategorySuggester` learns from history. See `docs/importacao.md`
- API (`/api/v1`, package `api/`): English camelCase JSON, money via `@Money` (string, 2 decimals), ISO dates, RFC 9457 errors (`ApiExceptionHandler`), nullable response fields need `@Schema(nullable = true)`. Bearer token auth (`security/`, `ApiSecurityConfig`, table `api_tokens` V6). After changing the API run `make api-types` (a test fails if `frontend/src/api/openapi.json` is stale)
- Native features: own plugin `ShareTargetPlugin.java` (registered in `MainActivity`, intent-filters in the manifest) + `@capacitor/local-notifications` (same version in `frontend/` and `mobile/`); JS side in `frontend/src/lib/native.ts`. `isNativeApp()` uses `Capacitor.isNativePlatform()`; e2e emulates the bridge (`androidBridge` + `Capacitor.PluginHeaders/nativePromise/nativeCallback`). Java only compiles in the APK CI (no Android SDK locally)
- In the Android app (`isNativeApp()`), the frontend asks for the server URL first and calls the API cross-origin (CORS); legacy links must be absolute (`server + path`). E2E simulates it in `e2e/app-nativo.spec.ts`
- New frontend is served by the backend at `/app` (`SpaController`, Vite `base: '/app/'`, router basename). Test Ionic interactions with Playwright, not jsdom (Ionic doesn't get React props/events in jsdom). For `aria-*` on Ionic components pass strings (`'true'`), not booleans
- Security: `/api/**` = Bearer token (`ApiSecurityConfig`); everything else is public except `/swagger-ui*`, `/v3/api-docs`, `/h2-console` (HTTP Basic, `SecurityConfig`). No sessions/CSRF/form login. Old UI URLs redirect via `WebConfig.LEGACY`
- `.opencode/` skills/agents about HTMX/Thymeleaf are obsolete (they carry a warning banner)
- Entity fields: Portuguese (`nome`, `data`, `valor`); DTO fields: English
