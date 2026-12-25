import axios from 'axios';

const GUEST_CART_KEY = 'banglestore_guest_cart_token';

// Access JWT is kept strictly in memory (never written to localStorage/sessionStorage).
// Tradeoff: refreshing the browser tab requires signing in again (no refresh tokens by design).
let accessToken = null;
let onUnauthorizedCallback = null;

export function setAccessToken(token) {
  accessToken = token || null;
}

export function getAccessToken() {
  return accessToken;
}

export function setUnauthorizedHandler(handler) {
  onUnauthorizedCallback = handler;
}

export function getGuestCartToken() {
  try {
    return localStorage.getItem(GUEST_CART_KEY);
  } catch {
    return null;
  }
}

export function setGuestCartToken(token) {
  try {
    if (token) localStorage.setItem(GUEST_CART_KEY, token);
    else localStorage.removeItem(GUEST_CART_KEY);
  } catch {
    // ignore storage restriction
  }
}

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api/v1',
  timeout: 15000,
});

api.interceptors.request.use((config) => {
  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`;
  }
  const guestToken = getGuestCartToken();
  if (guestToken) {
    config.headers['X-Cart-Token'] = guestToken;
  }
  return config;
});

api.interceptors.response.use(
  (response) => {
    const newGuestToken = response.headers?.['x-cart-token'];
    if (newGuestToken) {
      setGuestCartToken(newGuestToken);
    }
    return response;
  },
  (error) => {
    const status = error.response?.status;
    const url = error.config?.url || '';
    if (import.meta.env.DEV) {
      const method = (error.config?.method || 'GET').toUpperCase();
      const reqId = error.response?.headers?.['x-request-id'] || '-';
      const msg = error.response?.data?.message || error.message;
      // Never log request payloads, headers, tokens, or passwords.
      console.error(`[API ERR] ${method} ${url} status=${status ?? 'NETWORK'} reqId=${reqId} msg=${msg}`);
    }
    if (status === 401 && accessToken && !url.includes('/auth/')) {
      setAccessToken(null);
      onUnauthorizedCallback?.();
    }
    return Promise.reject(error);
  }
);

export function extractApiError(err, fallback = 'Something went wrong. Please try again.') {
  const payload = err?.response?.data;
  if (payload?.errors?.length) {
    return payload.errors[0];
  }
  return payload?.message || err?.message || fallback;
}

export function formatINR(value) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(Number(value || 0));
}

export default api;
