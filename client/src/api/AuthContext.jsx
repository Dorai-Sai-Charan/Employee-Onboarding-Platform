import { createContext, useContext, useEffect, useMemo, useState } from 'react';
import axios from 'axios';

const AuthContext = createContext(null);

// Relative by default so a production build served through Apache (which
// reverse-proxies /api/ and /audit-api/ to the two backends - see
// C:\Apache24\conf\httpd.conf) works with no config. `npm run dev` overrides
// these via .env.development to talk to the backends directly instead.
const JAVA_BASE = import.meta.env.VITE_API_BASE_URL || '/api';
const NODE_BASE = import.meta.env.VITE_AUDIT_API_BASE_URL || '/audit-api';
const STORAGE_KEY = 'eop.auth';

function readStoredSession() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

function writeStoredSession(session) {
  try {
    if (session) localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
    else localStorage.removeItem(STORAGE_KEY);
  } catch {
    // localStorage unavailable (private browsing, quota) - session just won't survive a reload.
  }
}

function toUser(data) {
  return {
    userId: data.userId,
    email: data.email,
    role: data.role,
    employeeId: data.employeeId > 0 ? data.employeeId : null,
    mustChangePassword: data.mustChangePassword,
  };
}

export function AuthProvider({ children }) {
  const [state, setState] = useState({ status: 'loading' });

  function handleUnauthorized() {
    writeStoredSession(null);
    setState({ status: 'anonymous' });
  }

  function buildAuthenticatedState(token, user) {
    const client = axios.create({ baseURL: JAVA_BASE });
    const auditClient = axios.create({ baseURL: NODE_BASE });
    for (const instance of [client, auditClient]) {
      instance.defaults.headers.common.Authorization = `Bearer ${token}`;
      instance.interceptors.response.use(
        (res) => res,
        (err) => {
          if (err.response?.status === 401) handleUnauthorized();
          return Promise.reject(err);
        },
      );
    }
    return { status: 'authenticated', token, user, client, auditClient };
  }

  useEffect(() => {
    const stored = readStoredSession();
    if (!stored) {
      setState({ status: 'anonymous' });
      return;
    }
    setState(buildAuthenticatedState(stored.token, stored.user));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  function applyLogin(data) {
    const user = toUser(data);
    writeStoredSession({ token: data.token, user });
    setState(buildAuthenticatedState(data.token, user));
  }

  async function login(email, password) {
    const anon = axios.create({ baseURL: JAVA_BASE });
    const { data } = await anon.post('/auth/login', { email, password });
    applyLogin(data);
  }

  async function register(email, password, role) {
    const anon = axios.create({ baseURL: JAVA_BASE });
    const { data } = await anon.post('/auth/register', { email, password, role });
    applyLogin(data);
  }

  function logout() {
    writeStoredSession(null);
    setState({ status: 'anonymous' });
  }

  async function changePassword(currentPassword, newPassword) {
    await state.client.post('/auth/change-password', { currentPassword, newPassword });
    const user = { ...state.user, mustChangePassword: false };
    writeStoredSession({ token: state.token, user });
    setState((prev) => ({ ...prev, user }));
  }

  async function forgotPassword(email) {
    const anon = axios.create({ baseURL: JAVA_BASE });
    await anon.post('/auth/forgot-password', { email });
  }

  const value = useMemo(
    () => ({ ...state, login, register, logout, changePassword, forgotPassword }),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [state],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
