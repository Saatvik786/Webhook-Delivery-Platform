import { createContext, useContext, useEffect, useMemo, useState } from "react";
import { api, type MeResponse, type TokenResponse } from "./api";

type AuthState = {
  accessToken: string | null;
  refreshToken: string | null;
  me: MeResponse | null;
  login: (tenantSlug: string, email: string, password: string) => Promise<void>;
  register: (tenantName: string, tenantSlug: string, email: string, password: string) => Promise<void>;
  logout: () => void;
};

const AuthContext = createContext<AuthState | null>(null);

const ACCESS_KEY = "wp.accessToken";
const REFRESH_KEY = "wp.refreshToken";

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [accessToken, setAccessToken] = useState<string | null>(() => localStorage.getItem(ACCESS_KEY));
  const [refreshToken, setRefreshToken] = useState<string | null>(() => localStorage.getItem(REFRESH_KEY));
  const [me, setMe] = useState<MeResponse | null>(null);

  function store(tokens: TokenResponse) {
    setAccessToken(tokens.accessToken);
    setRefreshToken(tokens.refreshToken);
    localStorage.setItem(ACCESS_KEY, tokens.accessToken);
    localStorage.setItem(REFRESH_KEY, tokens.refreshToken);
  }

  async function login(tenantSlug: string, email: string, password: string) {
    const tokens = await api<TokenResponse>("/api/v1/auth/login", {
      method: "POST",
      body: JSON.stringify({ tenantSlug, email, password }),
    });
    store(tokens);
    setMe(await api<MeResponse>("/api/v1/me", { token: tokens.accessToken }));
  }

  async function register(tenantName: string, tenantSlug: string, email: string, password: string) {
    const tokens = await api<TokenResponse>("/api/v1/auth/register", {
      method: "POST",
      body: JSON.stringify({ tenantName, tenantSlug, email, password }),
    });
    store(tokens);
    setMe(await api<MeResponse>("/api/v1/me", { token: tokens.accessToken }));
  }

  function logout() {
    setAccessToken(null);
    setRefreshToken(null);
    setMe(null);
    localStorage.removeItem(ACCESS_KEY);
    localStorage.removeItem(REFRESH_KEY);
  }

  useEffect(() => {
    if (!accessToken) {
      setMe(null);
      return;
    }
    api<MeResponse>("/api/v1/me", { token: accessToken })
      .then(setMe)
      .catch(() => logout());
  }, [accessToken]);

  const value = useMemo(
    () => ({ accessToken, refreshToken, me, login, register, logout }),
    [accessToken, refreshToken, me],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error("useAuth must be used within AuthProvider");
  }
  return ctx;
}
