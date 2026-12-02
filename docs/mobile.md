# YIPE no celular (Android)

O app Android é uma "casca" nativa ([Capacitor](https://capacitorjs.com)) que abre o seu servidor YIPE
em tela cheia, com ícone próprio, sem barra de navegador e mantendo o login.
Os dados continuam no **seu PC**. Nada passa por serviços de terceiros, e não há Open Finance nem assinatura.

```
Celular (app YIPE) ──Tailscale (VPN privada, grátis)──▶ PC (servidor YIPE + banco H2 em ./data)
```

## 1. Rodar o servidor no PC

Defina um usuário e senha (o padrão `admin/admin` só serve para testes):

Na **raiz do repositório**:

```bash
# Linux / macOS
export YIPE_USER=seu_usuario
export YIPE_PASSWORD='uma-senha-forte'
make run
# (equivale a: mvn -q -f backend/pom.xml -DskipTests package && java -jar backend/target/yipe-finance-0.0.1-SNAPSHOT.jar)
```

```powershell
# Windows (PowerShell)
$env:YIPE_USER="seu_usuario"; $env:YIPE_PASSWORD="uma-senha-forte"
mvn -q -f backend/pom.xml -DskipTests package
java -jar backend\target\yipe-finance-0.0.1-SNAPSHOT.jar
```

- Os dados ficam em `./data/yipe.mv.db`. **Faça backup dessa pasta** (ou use *Importar/Exportar → CSV*).
  Para mudar o local, use `YIPE_DATA_DIR=/caminho`.
- `PORT=9090` muda a porta (padrão 8080).
- `make dev` é o modo de desenvolvimento:
  banco em memória com dados de exemplo.

## 2. Tailscale (acesso do celular ao PC, de qualquer lugar)

1. Instale o Tailscale no PC (<https://tailscale.com/download>) e no celular (Play Store). Entre com a mesma conta.
   O plano pessoal é gratuito.
2. No PC, publique o YIPE com HTTPS dentro da sua rede privada:

   ```bash
   tailscale serve --bg 8080
   ```

   O comando mostra um endereço como `https://meu-pc.tail1234.ts.net`. Esse é o endereço do app.
   (Se o `serve` não estiver disponível, use `http://IP-TAILSCALE-DO-PC:8080`; o IP `100.x.y.z` aparece no app do Tailscale.)

Só aparelhos logados na sua conta Tailscale enxergam esse endereço. O YIPE **não** fica exposto na internet.

## 3. Instalar o app

1. No GitHub, abra **Releases** do repositório e baixe o `yipe.apk` mais recente **pelo celular**.
2. Abra o arquivo. O Android vai pedir para permitir "instalar apps desta fonte": permita.
3. Abra o YIPE, digite o endereço do passo 2 (ex.: `meu-pc.tail1234.ts.net`) e toque em **Conectar**.
   O app confere se o endereço responde como o YIPE antes de seguir.
4. Entre com seu usuário e senha. O login fica salvo no aparelho (token) até você sair ou trocar a senha no PC.

Para mudar de servidor: **Mais → Trocar servidor**.

### Recursos do app

- **Compartilhar → YIPE:** no e-mail do banco ou no gerenciador de arquivos, toque em *Compartilhar* (ou
  *Abrir com*) no `.ofx`/`.csv` e escolha **YIPE**. O app abre direto em *Importar extrato* com o arquivo
  escolhido: é só dizer de qual conta/cartão é e revisar.
- **Avisos de vencimento:** o app avisa às 9h, 2 dias antes e no dia do vencimento de cada fatura com valor a
  pagar. Na primeira vez o Android pede permissão para notificações. Os avisos são refeitos sempre que você abre
  o Início (pagou a fatura → o aviso some). Liga/desliga em **Mais → Avisos de vencimento de fatura**.
  O Início também mostra os **próximos vencimentos**.

> **Atualize o PC antes do app.** O app (a partir da etapa 4) conversa com a API `/api/v1`. Se o PC ainda estiver
> com uma versão antiga do YIPE, a tela de conexão avisa ("não respondeu como o YIPE atualizado"): rode
> `git pull` e `make run` no PC.

## 4. Gerar o APK (GitHub Actions)

O workflow `.github/workflows/android-apk.yml` compila o APK na nuvem (grátis) e:
- em PRs que mexem em `mobile/`, só valida o build (APK fica em *Artifacts*);
- em push na `master` (ou rodando manualmente em *Actions → App Android (APK) → Run workflow*),
  publica uma Release `android-vN` com o `yipe.apk`.

### Chave de assinatura (faça uma vez)

O Android só instala uma atualização por cima se o APK novo tiver **a mesma assinatura**.
Sem chave configurada, o workflow gera um APK de *debug* com assinatura diferente a cada build,
e para atualizar você teria que desinstalar o app. Para evitar isso:

```bash
keytool -genkeypair -v -keystore yipe.jks -alias yipe -keyalg RSA -keysize 2048 -validity 10000
```

(o `keytool` vem com o Java que você já usa para rodar o YIPE). Depois, em
**GitHub → Settings → Secrets and variables → Actions**, crie:

| Secret | Valor |
|---|---|
| `YIPE_KEYSTORE_BASE64` | conteúdo do `yipe.jks` em base64 (Linux/macOS: `base64 -w0 yipe.jks`; PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("yipe.jks"))`) |
| `YIPE_KEYSTORE_PASSWORD` | a senha escolhida no `keytool` |

Guarde o `yipe.jks` em local seguro e **nunca** o coloque no repositório.

### Build local (opcional)

Com Android Studio/SDK instalados:

```bash
cd mobile
npm install
npx cap sync android
npx cap open android   # abre no Android Studio; ou: cd android && ./gradlew assembleDebug
```

## Como o app funciona

- O APK leva as **telas do frontend dentro dele** (`frontend/dist` → `mobile/www/app`, por `npm run sync` em
  `mobile/` ou `make mobile-sync`). Ele abre `https://localhost/app/` e só os dados (API `/api/v1`) vêm pela rede.
- O endereço do servidor e o token ficam no armazenamento do app. Quem atualizar de uma versão anterior não
  precisa digitar o endereço de novo: o salvo pela tela de conexão antiga é reaproveitado.
- O backend libera CORS para a origem do app (`https://localhost`); veja `yipe.api.cors-origins`.
- "Versão antiga completa" (Mais) abre as telas antigas no servidor, dentro do app; o botão voltar retorna.
- O botão "voltar" do Android navega para a tela anterior e, na primeira, fecha o app (plugin `@capacitor/app`).
- Ícone e splash: `mobile/assets/` → `npm run assets` regenera os recursos Android.

### Limitações conhecidas

- O PC precisa estar ligado com o YIPE rodando. Para ficar sempre online, migre o servidor para uma VPS
  ou um mini-PC e só troque o endereço no app.
- Baixar o backup CSV dentro do app ainda não funciona (o app avisa); use o navegador em `/app`.
  Enviar arquivos (importar extrato) funciona normalmente.
- Os avisos são agendados no aparelho a partir do que o app viu na última abertura: uma fatura nova só ganha
  aviso depois que você abrir o app.
- Sem desbloqueio por digital por enquanto (ver `docs/arquitetura.md`).
- Primeira versão com as telas dentro do APK: se o topo das telas ficar por baixo da barra de status do
  Android, avise (é ajuste de área segura).
