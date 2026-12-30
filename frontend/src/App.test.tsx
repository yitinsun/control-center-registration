import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { AxiosError, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios';
import { beforeEach, describe, expect, it } from 'vitest';
import App from './App';
import { apiClient, getAccessToken, resetAuthClientForTests } from './api/apiClient';

type Call = {
  method: string;
  url: string;
};

const user = {
  id: '6f1c0b3e-1d2a-4c55-9a10-0e5b2a7c4d11',
  email: 'ada@example.com',
  username: 'ada.lovelace',
  fullName: 'Ada Lovelace',
  role: 'ROLE_USER',
};

const authBody = {
  accessToken: 'memory-only-access-token',
  expiresInSeconds: 600,
  user,
};

function pathOf(config: InternalAxiosRequestConfig): string {
  const raw = `${config.baseURL ?? ''}${config.url ?? ''}`;
  return raw.replace(/^https?:\/\/[^/]+/, '');
}

function ok(config: InternalAxiosRequestConfig, status: number, data: unknown): AxiosResponse {
  return {
    data,
    status,
    statusText: 'OK',
    headers: {},
    config,
  };
}

function fail(config: InternalAxiosRequestConfig, status: number, detail: string): never {
  const response = ok(config, status, {
    type: 'about:blank',
    title: 'Error',
    status,
    detail,
  });
  throw new AxiosError(detail, String(status), config, undefined, response);
}

describe('App', () => {
  let calls: Call[];
  let refreshStatus: number;

  beforeEach(() => {
    resetAuthClientForTests();
    localStorage.clear();
    sessionStorage.clear();
    calls = [];
    refreshStatus = 401;
    apiClient.defaults.adapter = async (config) => {
      const method = (config.method ?? 'get').toUpperCase();
      const url = pathOf(config);
      calls.push({ method, url });

      if (method === 'GET' && url.endsWith('/auth/csrf')) {
        return ok(config, 204, '');
      }
      if (method === 'POST' && url.endsWith('/auth/refresh')) {
        if (refreshStatus === 200) {
          return ok(config, 200, authBody);
        }
        fail(config, 401, 'Authentication failed');
      }
      if (method === 'POST' && url.endsWith('/auth/register')) {
        const body = JSON.parse(String(config.data)) as { email: string };
        if (body.email === 'taken@example.com') {
          fail(config, 409, 'Email or username is already registered');
        }
        return ok(config, 201, authBody);
      }
      if (method === 'POST' && url.endsWith('/auth/login')) {
        const body = JSON.parse(String(config.data)) as { password: string };
        if (body.password !== 'twelve-chars!') {
          fail(config, 401, 'Authentication failed');
        }
        return ok(config, 200, authBody);
      }
      if (method === 'POST' && url.endsWith('/auth/logout')) {
        return ok(config, 204, '');
      }
      if (method === 'GET' && url.endsWith('/control-center/me')) {
        return ok(config, 200, user);
      }
      fail(config, 404, 'Not found');
    };
  });

  it('bootstraps CSRF and shows the sign-in form when refresh fails', async () => {
    render(<App />);
    expect(await screen.findByRole('heading', { name: 'Control Center Sign In' })).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'GET' && call.url.endsWith('/auth/csrf'))).toBe(true);
    expect(screen.queryByText('Signed in as')).not.toBeInTheDocument();
  });

  it('registers a valid form and keeps the access token out of localStorage', async () => {
    const events = userEvent.setup();
    render(<App />);
    await screen.findByRole('heading', { name: 'Control Center Sign In' });
    await events.click(screen.getByRole('button', { name: 'Need an account? Register' }));
    await events.type(screen.getByLabelText('Full Name'), 'Ada Lovelace');
    await events.type(screen.getByLabelText('Username'), 'ada.lovelace');
    await events.type(screen.getByLabelText('Work Email'), 'ada@example.com');
    await events.type(screen.getByLabelText('Password'), 'twelve-chars!');
    await events.click(screen.getByRole('button', { name: 'Register Account' }));

    expect(await screen.findByText('Signed in as')).toBeInTheDocument();
    expect(screen.getByText('Ada Lovelace')).toBeInTheDocument();
    expect(calls.filter((call) => call.method === 'POST' && call.url.endsWith('/auth/register'))).toHaveLength(1);
    expect(localStorage.getItem('accessToken')).toBeNull();
    expect(localStorage.length).toBe(0);
    expect(getAccessToken()).toBe('memory-only-access-token');
  });

  it('signs in and shows the signed-in card', async () => {
    const events = userEvent.setup();
    render(<App />);
    await screen.findByRole('heading', { name: 'Control Center Sign In' });
    await events.type(screen.getByLabelText('Work Email'), 'ada@example.com');
    await events.type(screen.getByLabelText('Password'), 'twelve-chars!');
    await events.click(screen.getByRole('button', { name: 'Sign In' }));

    expect(await screen.findByText('Signed in as')).toBeInTheDocument();
    expect(calls.filter((call) => call.method === 'POST' && call.url.endsWith('/auth/login'))).toHaveLength(1);
  });

  it('shows one generic line after a sign-in 401', async () => {
    const events = userEvent.setup();
    render(<App />);
    await screen.findByRole('heading', { name: 'Control Center Sign In' });
    await events.type(screen.getByLabelText('Work Email'), 'ada@example.com');
    await events.type(screen.getByLabelText('Password'), 'wrong-password');
    await events.click(screen.getByRole('button', { name: 'Sign In' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Authentication failed');
    expect(screen.queryByText('Signed in as')).not.toBeInTheDocument();
  });

  it('shows problem detail after register 409', async () => {
    const events = userEvent.setup();
    render(<App />);
    await screen.findByRole('heading', { name: 'Control Center Sign In' });
    await events.click(screen.getByRole('button', { name: 'Need an account? Register' }));
    await events.type(screen.getByLabelText('Full Name'), 'Ada Lovelace');
    await events.type(screen.getByLabelText('Username'), 'ada.lovelace');
    await events.type(screen.getByLabelText('Work Email'), 'taken@example.com');
    await events.type(screen.getByLabelText('Password'), 'twelve-chars!');
    await events.click(screen.getByRole('button', { name: 'Register Account' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Email or username is already registered');
  });

  it('signs out and returns to the sign-in form', async () => {
    const events = userEvent.setup();
    render(<App />);
    await screen.findByRole('heading', { name: 'Control Center Sign In' });
    await events.type(screen.getByLabelText('Work Email'), 'ada@example.com');
    await events.type(screen.getByLabelText('Password'), 'twelve-chars!');
    await events.click(screen.getByRole('button', { name: 'Sign In' }));
    await screen.findByText('Signed in as');
    await events.click(screen.getByRole('button', { name: 'Sign out' }));

    expect(await screen.findByRole('heading', { name: 'Control Center Sign In' })).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'POST' && call.url.endsWith('/auth/logout'))).toBe(true);
  });

  it('restores the signed-in card from a startup refresh', async () => {
    refreshStatus = 200;
    render(<App />);
    expect(await screen.findByText('Signed in as')).toBeInTheDocument();
    expect(screen.getByText('Ada Lovelace')).toBeInTheDocument();
    await waitFor(() => {
      expect(calls.some((call) => call.method === 'POST' && call.url.endsWith('/auth/refresh'))).toBe(true);
    });
    expect(screen.queryByLabelText('Password')).not.toBeInTheDocument();
  });
});
