import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { getToken, login as apiLogin, logout as apiLogout, UNAUTHORIZED_EVENT } from '../api/client';

interface AuthState {
  loggedIn: boolean;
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

  const value = useMemo(() => ({ loggedIn, login, logout }), [loggedIn, login, logout]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth fora do AuthProvider');
  return ctx;
}
