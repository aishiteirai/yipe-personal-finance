# YIPE — comandos do monorepo. Rode sempre da raiz do repositório.
# `make` sem argumentos lista os comandos.

BACKEND_JAR := backend/target/yipe-finance-0.0.1-SNAPSHOT.jar

.PHONY: help run dev build test \
        backend-build backend-test backend-run backend-dev \
        frontend-install frontend-dev frontend-test frontend-build frontend-dist api-types \
        mobile-sync

help:
	@echo "Uso diário"
	@echo "  make run              Compila e roda o backend com banco persistente em ./data"
	@echo "                        (defina YIPE_USER e YIPE_PASSWORD antes)"
	@echo "  make dev              Backend em modo dev (banco em memória + dados de exemplo)"
	@echo ""
	@echo "Partes"
	@echo "  make backend-build    Gera $(BACKEND_JAR)"
	@echo "  make backend-test     Testes do backend"
	@echo "  make frontend-install Instala dependências do frontend"
	@echo "  make frontend-dev     Frontend em http://localhost:5173 (usa o backend em :8080)"
	@echo "  make frontend-test    Typecheck + testes do frontend"
	@echo "  make frontend-build   Build de produção em frontend/dist"
	@echo "  make api-types        Regenera os tipos TypeScript da API (frontend/src/api/schema.d.ts)"
	@echo "  make mobile-sync      Sincroniza o projeto Android (Capacitor)"
	@echo ""
	@echo "  make test             Testes de todas as partes"

# ---------- Backend (Spring Boot) ----------

# Inclui o frontend novo no jar (servido em /app) quando o Node estiver instalado.
backend-build: frontend-dist
	mvn -q -f backend/pom.xml -DskipTests package

backend-test:
	mvn -q -f backend/pom.xml test

# Roda da raiz para o banco continuar em ./data (mesmo lugar de antes da reorganização).
backend-run: backend-build
	java -jar $(BACKEND_JAR)

backend-dev:
	mvn -f backend/pom.xml spring-boot:run -Dspring-boot.run.profiles=dev

# ---------- Frontend (React + Ionic) ----------

frontend-install:
	npm --prefix frontend ci

frontend-dev:
	npm --prefix frontend run dev

frontend-test:
	npm --prefix frontend run typecheck
	npm --prefix frontend test

frontend-build:
	npm --prefix frontend run build

# Build do frontend só se houver Node; sem Node, o backend sobe só com as telas antigas.
frontend-dist:
	@if command -v npm >/dev/null 2>&1; then \
		[ -d frontend/node_modules ] || npm --prefix frontend ci; \
		npm --prefix frontend run build; \
	else \
		echo "Aviso: Node/npm não encontrado; o jar sai sem o frontend novo (/app)."; \
	fi

# Rode depois de mudar a API: atualiza openapi.json e schema.d.ts (ambos versionados).
api-types: backend-build
	./scripts/export-openapi.sh
	npm --prefix frontend run api:types

# ---------- App Android (Capacitor) ----------

# O APK leva o frontend dentro: build do frontend → copia para mobile/www/app → sincroniza o Android.
mobile-sync: frontend-build
	npm --prefix mobile ci
	npm --prefix mobile run sync

# ---------- Atalhos ----------

run: backend-run
dev: backend-dev
build: backend-build frontend-build
test: backend-test frontend-test
