import { afterEach, describe, expect, it, vi } from 'vitest';
import { checkServer, isNativeApp, normalizeServerUrl } from './server';

describe('endereço do servidor', () => {
  it.each([
    ['meu-pc.tail1234.ts.net', 'https://meu-pc.tail1234.ts.net'],
    ['https://meu-pc.tail1234.ts.net/', 'https://meu-pc.tail1234.ts.net'],
    ['https://meu-pc.tail1234.ts.net/app/', 'https://meu-pc.tail1234.ts.net'],
    ['https://meu-pc.tail1234.ts.net/dashboard', 'https://meu-pc.tail1234.ts.net'],
    ['100.64.1.2:8080', 'http://100.64.1.2:8080'],
    ['100.64.1.2', 'http://100.64.1.2'],
    ['meu-pc:8080', 'http://meu-pc:8080'],
    ['  http://192.168.0.10:8080/app  ', 'http://192.168.0.10:8080'],
  ])('%s → %s', (raw, expected) => {
    expect(normalizeServerUrl(raw)).toBe(expected);
  });

  it('rejeita vazio e lixo', () => {
    expect(normalizeServerUrl('')).toBeNull();
    expect(normalizeServerUrl('http://')).toBeNull();
  });
});

describe('checkServer', () => {
  afterEach(() => vi.unstubAllGlobals());
  const respond = (status: number, type = 'application/problem+json') =>
    vi.stubGlobal('fetch', vi.fn(async () => new Response('{}', { status, headers: { 'Content-Type': type } })));

  it('401 em JSON = servidor YIPE', async () => {
    respond(401);
    expect(await checkServer('https://x')).toBe('ok');
  });
  it('HTML ou outro status = não é a API do YIPE', async () => {
    respond(302, 'text/html');
    expect(await checkServer('https://x')).toBe('not-yipe');
  });
  it('falha de rede = inacessível', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('Failed to fetch'); }));
    expect(await checkServer('https://x')).toBe('unreachable');
  });
  it('detecta o app pela ponte nativa do Android', () => {
    expect(isNativeApp()).toBe(false);
    (window as unknown as { androidBridge: unknown }).androidBridge = { postMessage: () => undefined };
    expect(isNativeApp()).toBe(true);
    delete (window as unknown as { androidBridge?: unknown }).androidBridge;
  });
});
