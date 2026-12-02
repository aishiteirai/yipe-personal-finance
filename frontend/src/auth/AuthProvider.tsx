import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { getApiBaseUrl, getToken, login as apiLogin, logout as apiLogout, setApiBaseUrl, UNAUTHORIZED_EVENT } from '../api/client';
import { isNativeApp } from '../lib/server';

interface AuthState {
  loggedIn: boolean;
  /** Endereço do servidor (só no app Android; no navegador é a própria origem e fica vazio). */
  server: string;
  /** No app: precisa escolher o servidor antes de tudo. */
  needsServer: boolean;
  setServer(url: string): void;
  /** Sai e esquece o servidor (app Android: "Trocar servidor"). */
  resetServer(): Promise<void>;
  login(username: string, password: string): Promise<void>;
  logout(): Promise<void>;
}

const AuthContext = createContext<AuthState | null>(null);

function deviceName(): string {
  const ua = navigator.userAgent;
  const android = /Android[^;]*;\s*([^;)]+)/.exec(ua)?.[1]?.trim();
  if (ua.includes('YIPEApp')) return `App YIPE${android ? ` (${android})` : ''}`;
  if (android) return `Navegador (${android})`;
  return 'Navegador';
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [loggedIn, setLoggedIn] = useState(() => getToken() !== null);
  const [server, setServerState] = useState(() => getApiBaseUrl());
  const needsServer = isNativeApp() && !server;

  useEffect(() => {
    const onUnauthorized = () => {
      setLoggedIn(false);
      queryClient.clear();
    };
    window.addEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
  }, [queryClient]);

  const login = useCallback(async (username: string, password: string) => {
    await apiLogin(username, password, deviceName());
    setLoggedIn(true);
  }, []);

  const logout = useCallback(async () => {
    try {
      await apiLogout();
    } finally {
      queryClient.clear();
      setLoggedIn(false);
    }
  }, [queryClient]);

  const setServer = useCallback((url: string) => {
    setApiBaseUrl(url);
    setServerState(url);
  }, []);

  const resetServer = useCallback(async () => {
    try {
      if (getToken()) await apiLogout();
    } catch {
      /* servidor fora do ar: troca mesmo assim */
    }
    queryClient.clear();
    setApiBaseUrl(null);
    setServerState('');
    setLoggedIn(false);
  }, [queryClient]);

  const value = useMemo(
    () => ({ loggedIn, login, logout, server, needsServer, setServer, resetServer }),
    [loggedIn, login, logout, server, needsServer, setServer, resetServer],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth fora do AuthProvider');
  return ctx;
}
