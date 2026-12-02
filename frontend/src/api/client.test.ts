import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api, ApiError, formatMoney, getToken, isLoggedIn, login, logout, setApiBaseUrl } from './client';

function jsonResponse(status: number, body: unknown): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('cliente da API', () => {
  const fetchMock = vi.fn<typeof fetch>();

  beforeEach(() => {
    localStorage.clear();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });
  afterEach(() => vi.unstubAllGlobals());

  it('login guarda o token e as próximas chamadas enviam Bearer', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse(200, { token: 'abc', username: 'ryan' }));
    expect(await login('ryan', 'segredo', 'Pixel')).toBe('ryan');
    expect(getToken()).toBe('abc');

    fetchMock.mockResolvedValueOnce(jsonResponse(200, { username: 'ryan' }));
    await api('/auth/me');
    const headers = new Headers(fetchMock.mock.calls[1][1]?.headers);
    expect(headers.get('Authorization')).toBe('Bearer abc');
  });

  it('usa a URL do servidor configurada (app Android)', async () => {
    setApiBaseUrl('https://meu-pc.tail1234.ts.net/');
    fetchMock.mockResolvedValueOnce(jsonResponse(200, []));
    await api('/accounts');
    expect(fetchMock.mock.calls[0][0]).toBe('https://meu-pc.tail1234.ts.net/api/v1/accounts');
  });

  it('401 apaga o token e lança ApiError com a mensagem da API', async () => {
    localStorage.setItem('yipe.token', 'velho');
    fetchMock.mockResolvedValueOnce(jsonResponse(401, { status: 401, detail: 'Faça login para usar a API.' }));
    await expect(api('/dashboard')).rejects.toMatchObject({ status: 401, message: 'Faça login para usar a API.' });
    expect(isLoggedIn()).toBe(false);
  });

  it('400 traz os erros por campo', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse(400, { detail: 'Dados inválidos.', errors: { amount: 'deve ser maior que 0' } }));
    const error = (await api('/transactions', { method: 'POST', body: '{}' }).catch((e) => e)) as ApiError;
    expect(error).toBeInstanceOf(ApiError);
    expect(error.fieldErrors).toEqual({ amount: 'deve ser maior que 0' });
  });

  it('sem rede vira ApiError status 0 com mensagem amigável', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'));
    await expect(api('/dashboard')).rejects.toMatchObject({ status: 0, message: 'Sem conexão com o servidor YIPE.' });
  });

  it('204 devolve undefined e logout apaga o token mesmo se a API falhar', async () => {
    localStorage.setItem('yipe.token', 'abc');
    fetchMock.mockRejectedValueOnce(new TypeError('offline'));
    await expect(logout()).rejects.toBeInstanceOf(ApiError);
    expect(getToken()).toBeNull();

    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));
    expect(await api('/transactions/1', { method: 'DELETE' })).toBeUndefined();
  });

  it('formata dinheiro em reais', () => {
    expect(formatMoney('1234.56').replace(/\s/g, ' ')).toBe('R$ 1.234,56');
    expect(formatMoney('-32.50').replace(/\s/g, ' ')).toBe('-R$ 32,50');
  });
});
