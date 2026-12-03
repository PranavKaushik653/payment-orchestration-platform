import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { authApi, getAuthToken, setAuthToken, UNAUTHORIZED_EVENT } from '../api/client';
import type { LoginResponse } from '../types/api';

export interface AuthUser {
  username: string;
  merchantId: string;
  merchantName: string;
}

interface AuthContextValue {
  user: AuthUser | null;
  isAuthenticated: boolean;
  login: (username: string, password: string) => Promise<void>;
  signup: (username: string, password: string, businessName: string) => Promise<void>;
  logout: () => Promise<void>;
}

const USER_KEY = 'payorchestra.console_user';
const AuthContext = createContext<AuthContextValue | null>(null);

function loadUser(): AuthUser | null {
  if (typeof window === 'undefined' || !getAuthToken()) return null;
  try {
    const raw = sessionStorage.getItem(USER_KEY);
    return raw ? (JSON.parse(raw) as AuthUser) : null;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(loadUser);

  const accept = useCallback((r: LoginResponse) => {
    setAuthToken(r.token);
    const u: AuthUser = { username: r.username, merchantId: r.merchantId, merchantName: r.merchantName };
    sessionStorage.setItem(USER_KEY, JSON.stringify(u));
    setUser(u);
  }, []);

  const clear = useCallback(() => {
    setAuthToken(null);
    sessionStorage.removeItem(USER_KEY);
    sessionStorage.removeItem('payorchestra.active_session_token');
    setUser(null);
  }, []);

  // The API client fires this when the server says the session is gone (expired, revoked, signed out elsewhere)
  useEffect(() => {
    const onUnauthorized = () => clear();
    window.addEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
  }, [clear]);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isAuthenticated: user !== null,
      login: async (username, password) => accept(await authApi.login(username, password)),
      signup: async (username, password, businessName) => accept(await authApi.signup(username, password, businessName)),
      logout: async () => {
        try {
          await authApi.logout();
        } catch {
          /* the token is dropped locally either way */
        }
        clear();
      },
    }),
    [user, accept, clear],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>');
  return ctx;
}

export function RequireAuth({ children }: { children: ReactNode }) {
  const { isAuthenticated } = useAuth();
  const location = useLocation();
  if (!isAuthenticated) return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  return <>{children}</>;
}
