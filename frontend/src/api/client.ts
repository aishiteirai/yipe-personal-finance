/**
 * Cliente HTTP da API do YIPE (backend Spring Boot em /api/v1).
 *
 * - No navegador, a API fica na mesma origem (em dev, o Vite encaminha /api para :8080).
 * - No app Android, o frontend roda de dentro do APK e a URL do servidor é configurada pelo usuário
 *   (ex.: https://meu-pc.tailnet.ts.net); ela é guardada com setApiBaseUrl().
 *
 * A autenticação por token entra na etapa 2 (ver docs/arquitetura.md).
 */
const STORAGE_KEY = 'yipe.apiBaseUrl';

export function getApiBaseUrl(): string {
  try {
    return localStorage.getItem(STORAGE_KEY) ?? '';
  } catch {
    return '';
  }
}

export function setApiBaseUrl(url: string): void {
  try {
    localStorage.setItem(STORAGE_KEY, url.replace(/\/+$/, ''));
  } catch {
    /* armazenamento indisponível: segue com a mesma origem */
  }
}

export class ApiError extends Error {
  constructor(public readonly status: number, message: string) {
    super(message);
  }
}

export async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${getApiBaseUrl()}/api/v1${path}`, {
    ...init,
    headers: { Accept: 'application/json', 'Content-Type': 'application/json', ...init?.headers },
  });
  if (!response.ok) {
    throw new ApiError(response.status, `Erro ${response.status} em ${path}`);
  }
  return (response.status === 204 ? undefined : await response.json()) as T;
}
