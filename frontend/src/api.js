// API paths in this application are rooted at /api. Keep the default base empty
// so browsers use the same origin in production and Vite can proxy requests in dev.
// An explicit absolute base is retained only for intentional local/remote overrides.
const API_BASE = (import.meta.env.VITE_API_BASE_URL ?? '').trim().replace(/\/+$/, '');
const TOKEN_KEY = 'kirana.access-token';
const REFRESH_TOKEN_KEY = 'kirana.refresh-token';
const AUTH_EXPIRED_EVENT = 'kirana:auth-expired';

const NON_REFRESHABLE_PATHS = new Set([
  '/api/v1/auth/login',
  '/api/v1/auth/register',
  '/api/v1/auth/refresh',
  '/api/v1/auth/logout',
  '/api/v1/auth/accept-invitation',
]);

let refreshPromise = null;

export function getToken() { return sessionStorage.getItem(TOKEN_KEY); }
export function getRefreshToken() { return sessionStorage.getItem(REFRESH_TOKEN_KEY); }
export function saveToken(accessToken, refreshToken) {
  if (accessToken) sessionStorage.setItem(TOKEN_KEY, accessToken);
  if (refreshToken) sessionStorage.setItem(REFRESH_TOKEN_KEY, refreshToken);
}
export function clearToken() {
  sessionStorage.removeItem(TOKEN_KEY);
  sessionStorage.removeItem(REFRESH_TOKEN_KEY);
}

function notifyAuthExpired() {
  clearToken();
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent(AUTH_EXPIRED_EVENT));
  }
}

function requestUrl(path) {
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  return `${API_BASE}${normalizedPath}`;
}

function normalizedPathname(path) {
  const normalized = path.startsWith('/') ? path : `/${path}`;
  return normalized.split('?')[0];
}

export async function refreshAccessToken() {
  if (refreshPromise) return refreshPromise;

  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    notifyAuthExpired();
    throw new Error('Session expired. Please sign in again.');
  }

  refreshPromise = (async () => {
    let response;
    try {
      response = await fetch(requestUrl('/api/v1/auth/refresh'), {
        method: 'POST',
        headers: {
          Accept: 'application/json',
          'Content-Type': 'application/json',
        },
        credentials: 'same-origin',
        body: JSON.stringify({ refreshToken }),
      });
    } catch {
      const service = API_BASE || 'the current site';
      throw new Error(`Cannot reach ${service}. Check that the backend service is running.`);
    }

    const payload = await response.json().catch(() => null);
    if (!response.ok || payload?.success === false || !payload?.data?.accessToken) {
      notifyAuthExpired();
      const message = payload?.message || payload?.detail || 'Session expired. Please sign in again.';
      throw new Error(message);
    }

    saveToken(payload.data.accessToken, payload.data.refreshToken);
    return payload.data;
  })().finally(() => {
    refreshPromise = null;
  });

  return refreshPromise;
}

export async function logoutSession() {
  const refreshToken = getRefreshToken();
  clearToken();
  if (!refreshToken) return;
  try {
    await fetch(requestUrl('/api/v1/auth/logout'), {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
      },
      credentials: 'same-origin',
      body: JSON.stringify({ refreshToken }),
    });
  } catch {
    // Best-effort revocation; local tokens are already cleared.
  }
}

export async function api(path, options = {}) {
  const { _retried = false, ...fetchOptions } = options;
  const headers = new Headers(fetchOptions.headers || {});
  headers.set('Accept', 'application/json');
  if (fetchOptions.body !== undefined) headers.set('Content-Type', 'application/json');

  const token = getToken();
  if (token) headers.set('Authorization', `Bearer ${token}`);

  const url = requestUrl(path);
  let response;
  try {
    response = await fetch(url, {
      ...fetchOptions,
      headers,
      // Explicitly retain same-origin cookie behavior for deployments that use
      // same-origin cookies; this does not enable cross-origin credentials.
      credentials: fetchOptions.credentials ?? 'same-origin',
      body: fetchOptions.body === undefined ? undefined : JSON.stringify(fetchOptions.body),
    });
  } catch {
    const service = API_BASE || 'the current site';
    throw new Error(`Cannot reach ${service}. Check that the backend service is running.`);
  }

  const pathname = normalizedPathname(path);
  if (response.status === 401 && !_retried && !NON_REFRESHABLE_PATHS.has(pathname) && getRefreshToken()) {
    await refreshAccessToken();
    return api(path, { ...options, _retried: true });
  }

  const payload = await response.json().catch(() => null);
  if (!response.ok || payload?.success === false) {
    const message = payload?.message || payload?.detail || `Request failed (${response.status}).`;
    if (response.status === 401 && !NON_REFRESHABLE_PATHS.has(pathname)) {
      notifyAuthExpired();
    }
    throw new Error(message);
  }
  return payload?.data;
}

// Empty in same-origin mode; useful for the sign-in screen's connection hint.
export const apiBase = API_BASE;
export const authExpiredEvent = AUTH_EXPIRED_EVENT;
