import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { useAuthStore } from '@/store/useAppStore';
import type { AuthResponse } from '@/types/api';
import {
  enqueueMutation,
  getCache,
  listQueuedMutations,
  markMutationConflict,
  putCache,
  removeQueuedMutation
} from './offlineDb';

const baseURL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

export const api = axios.create({
  baseURL,
  headers: { 'Content-Type': 'application/json' }
});

api.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = useAuthStore.getState().accessToken;
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

let refreshPromise: Promise<string | null> | null = null;

api.interceptors.response.use(
  (response) => {
    if (response.config.method?.toLowerCase() === 'get' && response.config.url) {
      putCache(response.config.url, response.data);
    }
    return response;
  },
  async (error: AxiosError) => {
    const original = error.config as (InternalAxiosRequestConfig & { _retry?: boolean }) | undefined;

    // Offline-first fallback for cached GET reads and queued POST/PUT/DELETE writes
    if (!error.response && original?.url) {
      const method = original.method?.toUpperCase();
      if (method === 'GET') {
        const cached = await getCache(original.url);
        if (cached !== null) {
          return Promise.resolve({ ...error, data: cached, status: 200, statusText: 'OK (Offline Cache)', headers: {}, config: original });
        }
      } else if (method === 'POST' && original.url.includes('/transactions') && !original.url.includes('/receipt')) {
        await enqueueMutation({
          method: 'POST',
          url: original.url,
          body: typeof original.data === 'string' ? JSON.parse(original.data) : original.data
        });
        return Promise.resolve({ data: { queuedOffline: true }, status: 202, statusText: 'Queued Offline', headers: {}, config: original });
      }
    }

    if (error.response?.status === 401 && original && !original._retry && !original.url?.includes('/auth/')) {
      original._retry = true;
      const { refreshToken, setSession, clearSession } = useAuthStore.getState();

      if (!refreshToken) {
        clearSession();
        return Promise.reject(error);
      }

      if (!refreshPromise) {
        refreshPromise = axios
          .post<AuthResponse>(`${baseURL}/auth/refresh`, { refreshToken })
          .then((res) => {
            setSession(res.data.accessToken, res.data.refreshToken, res.data.user);
            return res.data.accessToken;
          })
          .catch(() => {
            clearSession();
            return null;
          })
          .finally(() => {
            refreshPromise = null;
          });
      }

      const newAccess = await refreshPromise;
      if (newAccess) {
        original.headers.Authorization = `Bearer ${newAccess}`;
        return api(original);
      }
    }
    return Promise.reject(error);
  }
);

export function getApiErrorMessage(err: unknown): string {
  if (axios.isAxiosError(err)) {
    if (!err.response) {
      return 'Unable to reach the FinTrack server. Please check your connection and try again.';
    }
    const data = err.response.data as { message?: string; fieldErrors?: Record<string, string> } | string | undefined;
    if (data && typeof data === 'object') {
      if (data.fieldErrors) {
        const first = Object.values(data.fieldErrors)[0];
        if (first) return first;
      }
      if (data.message) return data.message;
    }
    if (err.response.status === 404 || err.response.status === 405) {
      return 'The FinTrack API endpoint is unavailable. Please try again shortly.';
    }
    if (err.response.status >= 500) {
      return 'The FinTrack server encountered an error. Please try again in a moment.';
    }
  }
  return 'Something went wrong. Please try again.';
}

/**
 * Drains offline-queued mutations once connectivity returns, marking conflicts safely.
 */
export async function syncOfflineQueue(): Promise<{ synced: number; conflicts: number }> {
  const queue = await listQueuedMutations();
  let synced = 0;
  let conflicts = 0;

  for (const item of queue) {
    if (item.status !== 'PENDING' || !item.id) continue;
    try {
      await api.request({ method: item.method, url: item.url, data: item.body });
      await removeQueuedMutation(item.id);
      synced++;
    } catch (err) {
      if (axios.isAxiosError(err) && err.response && err.response.status >= 400 && err.response.status < 500) {
        await markMutationConflict(item, getApiErrorMessage(err));
        conflicts++;
      }
    }
  }
  return { synced, conflicts };
}
