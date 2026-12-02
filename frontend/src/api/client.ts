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

export function getApiBaseUrl(): string {
  return read(BASE_URL_KEY) ?? '';
}

export function setApiBaseUrl(url: string): void {
  write(BASE_URL_KEY, url.replace(/\/+$/, ''));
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

  if (response.status === 401) write(TOKEN_KEY, null);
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

/** "1234.56" → "R$ 1.234,56". A API envia dinheiro como string para não perder precisão. */
const BRL = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
export function formatMoney(amount: string): string {
  return BRL.format(Number(amount));
}
