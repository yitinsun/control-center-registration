import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios';

export type UserSummary = {
  id: string;
  email: string;
  username: string;
  fullName: string;
  role: string;
};

export type AuthResponse = {
  accessToken: string;
  expiresInSeconds: number;
  user: UserSummary;
};

export type RegisterRequest = {
  fullName: string;
  username: string;
  email: string;
  password: string;
};

export type LoginRequest = {
  email: string;
  password: string;
};

type ProblemBody = {
  detail?: string;
};

const apiBase = import.meta.env.VITE_API_URL ?? '/api/v1';

let accessToken: string | null = null;
let refreshWaiters: Promise<AuthResponse | null> | null = null;
let bootstrapOnce: Promise<AuthResponse | null> | null = null;

export const apiClient = axios.create({
  baseURL: apiBase,
  withCredentials: true,
  withXSRFToken: true,
  xsrfCookieName: 'XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
});

export function getAccessToken(): string | null {
  return accessToken;
}

export function clearAccessToken(): void {
  accessToken = null;
}

export function resetAuthClientForTests(): void {
  accessToken = null;
  refreshWaiters = null;
  bootstrapOnce = null;
}

export function problemDetail(error: unknown, fallback: string): string {
  if (axios.isAxiosError(error)) {
    const body = error.response?.data as ProblemBody | undefined;
    if (typeof body?.detail === 'string' && body.detail.trim().length > 0) {
      return body.detail;
    }
  }
  return fallback;
}

apiClient.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const original = error.config as (InternalAxiosRequestConfig & { _retry?: boolean }) | undefined;
    const url = original?.url ?? '';
    const isAuthPath = url.includes('/auth/');
    if (error.response?.status === 401 && original && !original._retry && !isAuthPath) {
      original._retry = true;
      const refreshed = await refreshOnce();
      if (refreshed) {
        original.headers.Authorization = `Bearer ${refreshed.accessToken}`;
        return apiClient(original);
      }
    }
    return Promise.reject(error);
  },
);

export async function bootstrapCsrf(): Promise<void> {
  await apiClient.get('/auth/csrf');
}

export async function refreshSession(): Promise<AuthResponse> {
  const response = await apiClient.post<AuthResponse>('/auth/refresh');
  accessToken = response.data.accessToken;
  await bootstrapCsrf();
  return response.data;
}

async function refreshOnce(): Promise<AuthResponse | null> {
  if (!refreshWaiters) {
    refreshWaiters = refreshSession()
      .catch(() => {
        accessToken = null;
        return null;
      })
      .finally(() => {
        refreshWaiters = null;
      });
  }
  return refreshWaiters;
}

async function runBootstrap(): Promise<AuthResponse | null> {
  await bootstrapCsrf();
  try {
    return await refreshSession();
  } catch {
    accessToken = null;
    return null;
  }
}

export function bootstrapSession(): Promise<AuthResponse | null> {
  if (!bootstrapOnce) {
    bootstrapOnce = runBootstrap();
  }
  return bootstrapOnce;
}

export async function registerAccount(body: RegisterRequest): Promise<AuthResponse> {
  const response = await apiClient.post<AuthResponse>('/auth/register', body);
  accessToken = response.data.accessToken;
  await bootstrapCsrf();
  return response.data;
}

export async function login(body: LoginRequest): Promise<AuthResponse> {
  const response = await apiClient.post<AuthResponse>('/auth/login', body);
  accessToken = response.data.accessToken;
  await bootstrapCsrf();
  return response.data;
}

export async function logout(): Promise<void> {
  await apiClient.post('/auth/logout');
  accessToken = null;
  await bootstrapCsrf();
}

export async function fetchCurrentUser(): Promise<UserSummary> {
  const response = await apiClient.get<UserSummary>('/control-center/me');
  return response.data;
}
