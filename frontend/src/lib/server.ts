/**
 * Endereço do servidor YIPE no app Android. No navegador a API fica na mesma origem e nada disto é usado.
 */

import { Capacitor } from '@capacitor/core';

/** Rodando dentro do app Android? (mesma detecção que os plugins do Capacitor usam: a ponte nativa) */
export function isNativeApp(): boolean {
  return Capacitor.isNativePlatform();
}

/**
 * Normaliza o que a pessoa digitou: tira espaços, barra final e um "/app" ou "/dashboard" colado do navegador,
 * e completa o protocolo (IP ou host com porta → http; nomes, como *.ts.net → https).
 */
export function normalizeServerUrl(raw: string): string | null {
  let url = raw.trim().replace(/\/+$/, '');
  if (!url || /^https?:\/*$/i.test(url)) return null;
  if (!/^https?:\/\//i.test(url)) {
    const ipOrPort = /^(\d{1,3}\.){3}\d{1,3}(:\d+)?(\/.*)?$/.test(url) || /^[^/]+:\d+(\/.*)?$/.test(url);
    url = `${ipOrPort ? 'http' : 'https'}://${url}`;
  }
  try {
    const u = new URL(url);
    const path = u.pathname.replace(/\/(app|dashboard|login)(\/.*)?$/, '').replace(/\/+$/, '');
    return `${u.protocol}//${u.host}${path}`;
  } catch {
    return null;
  }
}

export type ServerCheck = 'ok' | 'unreachable' | 'not-yipe';

/**
 * Confere se o endereço responde como a API do YIPE: sem token, /api/v1/auth/me devolve 401 em JSON.
 * (Um servidor YIPE antigo, sem a API nova, responde outra coisa.)
 */
export async function checkServer(base: string, timeoutMs = 8000): Promise<ServerCheck> {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    const res = await fetch(`${base}/api/v1/auth/me`, { signal: ctrl.signal, headers: { Accept: 'application/json' } });
    const isJson = (res.headers.get('Content-Type') ?? '').includes('json');
    return (res.status === 401 || res.status === 200) && isJson ? 'ok' : 'not-yipe';
  } catch {
    return 'unreachable';
  } finally {
    clearTimeout(timer);
  }
}
