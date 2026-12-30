import { describe, expect, it } from 'vitest';
import axios, { type AxiosResponse } from 'axios';

const apiBase = process.env.AUTH_API_BASE;

type CookieJar = {
  csrf?: string;
  refresh?: string;
};

function capture(jar: CookieJar, response: AxiosResponse): void {
  const raw = response.headers['set-cookie'];
  const values = Array.isArray(raw) ? raw : raw ? [raw] : [];
  for (const value of values) {
    if (value.startsWith('XSRF-TOKEN=')) {
      jar.csrf = value.split(';', 1)[0].slice('XSRF-TOKEN='.length);
    }
    if (value.startsWith('cc_refresh_token=')) {
      const token = value.split(';', 1)[0].slice('cc_refresh_token='.length);
      jar.refresh = token.length > 0 ? token : undefined;
    }
  }
}

function cookieHeader(jar: CookieJar): string {
  const parts: string[] = [];
  if (jar.csrf) {
    parts.push(`XSRF-TOKEN=${jar.csrf}`);
  }
  if (jar.refresh) {
    parts.push(`cc_refresh_token=${jar.refresh}`);
  }
  return parts.join('; ');
}

describe.skipIf(!apiBase)('local backend integration', () => {
  it('registers, signs out, signs in, and restores the session from refresh', async () => {
    const client = axios.create({
      baseURL: `${apiBase}/api/v1`,
      withCredentials: true,
      validateStatus: () => true,
    });
    const jar: CookieJar = {};
    const suffix = Date.now().toString();
    const email = `ui-${suffix}@example.com`;
    const username = `user${suffix}`.slice(0, 30);
    const password = 'twelve-chars!';

    const csrf = await client.get('/auth/csrf');
    expect(csrf.status).toBe(204);
    capture(jar, csrf);

    const registered = await client.post(
      '/auth/register',
      {
        fullName: 'Ada Lovelace',
        username,
        email,
        password,
      },
      {
        headers: {
          Cookie: cookieHeader(jar),
          'X-XSRF-TOKEN': jar.csrf ?? '',
        },
      },
    );
    expect(registered.status).toBe(201);
    expect(registered.data.user.fullName).toBe('Ada Lovelace');
    capture(jar, registered);

    const csrfAfterRegister = await client.get('/auth/csrf', {
      headers: { Cookie: cookieHeader(jar) },
    });
    capture(jar, csrfAfterRegister);

    const loggedOut = await client.post('/auth/logout', '', {
      headers: {
        Cookie: cookieHeader(jar),
        'X-XSRF-TOKEN': jar.csrf ?? '',
      },
    });
    expect(loggedOut.status).toBe(204);
    capture(jar, loggedOut);

    const csrfAfterLogout = await client.get('/auth/csrf', {
      headers: { Cookie: cookieHeader(jar) },
    });
    capture(jar, csrfAfterLogout);

    const signedIn = await client.post(
      '/auth/login',
      { email, password },
      {
        headers: {
          Cookie: cookieHeader(jar),
          'X-XSRF-TOKEN': jar.csrf ?? '',
        },
      },
    );
    expect(signedIn.status).toBe(200);
    expect(signedIn.data.user.fullName).toBe('Ada Lovelace');
    capture(jar, signedIn);

    const csrfAfterLogin = await client.get('/auth/csrf', {
      headers: { Cookie: cookieHeader(jar) },
    });
    capture(jar, csrfAfterLogin);

    const restored = await client.post('/auth/refresh', '', {
      headers: {
        Cookie: cookieHeader(jar),
        'X-XSRF-TOKEN': jar.csrf ?? '',
      },
    });
    expect(restored.status).toBe(200);
    expect(restored.data.user.fullName).toBe('Ada Lovelace');
  });
});
