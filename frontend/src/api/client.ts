/**
 * Cliente HTTP da API do YIPE (backend Spring Boot em /api/v1).
 *
 * - No navegador, a API fica na mesma origem (em dev, o Vite encaminha /api para :8080).
 * - No app Android, o frontend roda de dentro do APK e a URL do servidor é configurada pelo usuário
 *   (ex.: https://meu-pc.tailnet.ts.net) com setApiBaseUrl().
 * - Autenticação: login() guarda o token e toda requisição envia "Authorization: Bearer <token>".
 *   Um 401 apaga o token (sessão expirada/revogada) para a interface voltar ao login.
 *
 * Tipos: gerados da especificação OpenAPI (`make api-types`), em ./schema.d.ts.
 */
import type { components } from './schema';

export type Schemas = components['schemas'];

const BASE_URL_KEY = 'yipe.apiBaseUrl';
export const UNAUTHORIZED_EVENT = 'yipe:unauthorized';
const TOKEN_KEY = 'yipe.token';

function read(key: string): string | null {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

function write(key: string, value: string | null): void {
  try {
    if (value === null) localStorage.removeItem(key);
    else localStorage.setItem(key, value);
  } catch {
    /* armazenamento indisponível */
  }
}

/** Chave usada pela tela de conexão do app antigo (até a etapa 3): reaproveitada na primeira abertura. */
const LEGACY_SERVER_KEY = 'yipe.serverUrl';

export function getApiBaseUrl(): string {
  const current = read(BASE_URL_KEY);
  if (current !== null) return current;
  const legacy = read(LEGACY_SERVER_KEY);
  if (legacy) {
    write(BASE_URL_KEY, legacy.replace(/\/+$/, ''));
    return legacy.replace(/\/+$/, '');
  }
  return '';
}

export function setApiBaseUrl(url: string | null): void {
  write(BASE_URL_KEY, url === null ? null : url.replace(/\/+$/, ''));
  if (url === null) write(LEGACY_SERVER_KEY, null);
}

export function getToken(): string | null {
  return read(TOKEN_KEY);
}

export function isLoggedIn(): boolean {
  return getToken() !== null;
}

/** Erro da API no formato Problem Details (RFC 9457). */
export class ApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
    public readonly fieldErrors: Record<string, string> = {},
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  headers.set('Accept', 'application/json');
  if (init.body && !(init.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  const token = getToken();
  if (token) headers.set('Authorization', `Bearer ${token}`);

  let response: Response;
  try {
    response = await fetch(`${getApiBaseUrl()}/api/v1${path}`, { ...init, headers });
  } catch {
    throw new ApiError(0, 'Sem conexão com o servidor YIPE.');
  }

  if (response.status === 401 && token) {
    write(TOKEN_KEY, null);
    // Avisa a interface (AuthProvider) para voltar à tela de login.
    window.dispatchEvent(new Event(UNAUTHORIZED_EVENT));
  }
  if (!response.ok) {
    let detail = `Erro ${response.status}`;
    let fieldErrors: Record<string, string> = {};
    try {
      const problem = await response.json();
      detail = problem.detail ?? detail;
      fieldErrors = problem.errors ?? {};
    } catch {
      /* corpo não é JSON */
    }
    throw new ApiError(response.status, detail, fieldErrors);
  }
  if (response.status === 204) return undefined as T;
  return (await response.json()) as T;
}

/** Baixa um arquivo da API (ex.: backup CSV) com o token, e salva com o nome sugerido pelo servidor. */
export async function downloadFile(path: string, fallbackName: string): Promise<void> {
  const token = getToken();
  const response = await fetch(`${getApiBaseUrl()}/api/v1${path}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  if (!response.ok) throw new ApiError(response.status, `Erro ${response.status} ao baixar o arquivo.`);
  const disposition = response.headers.get('Content-Disposition') ?? '';
  const name = /filename="?([^";]+)"?/.exec(disposition)?.[1] ?? fallbackName;
  const url = URL.createObjectURL(await response.blob());
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export async function login(username: string, password: string, device?: string): Promise<string> {
  const res = await api<Schemas['LoginResponse']>('/auth/login', {
    method: 'POST',
    body: JSON.stringify({ username, password, device }),
  });
  write(TOKEN_KEY, res.token);
  return res.username;
}

export async function logout(): Promise<void> {
  try {
    await api<void>('/auth/logout', { method: 'POST' });
  } finally {
    write(TOKEN_KEY, null);
  }
}

export { formatMoney } from '../lib/money';
