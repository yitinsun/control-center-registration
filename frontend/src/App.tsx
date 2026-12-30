import { useEffect, useState } from 'react';
import AuthForm, { type AuthFormValues, type AuthMode } from './components/AuthForm';
import {
  bootstrapSession,
  login,
  logout,
  problemDetail,
  registerAccount,
  type UserSummary,
} from './api/apiClient';

const SIGN_IN_FAILURE = 'Authentication failed';

export default function App() {
  const [ready, setReady] = useState(false);
  const [user, setUser] = useState<UserSummary | null>(null);
  const [mode, setMode] = useState<AuthMode>('signin');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let cancelled = false;
    bootstrapSession()
      .then((session) => {
        if (cancelled) {
          return;
        }
        setUser(session?.user ?? null);
        setReady(true);
      })
      .catch(() => {
        if (!cancelled) {
          setUser(null);
          setReady(true);
        }
      });
    return () => {
      cancelled = true;
    };
  }, []);

  async function handleAuth(values: AuthFormValues) {
    setBusy(true);
    setError(null);
    try {
      const session =
        mode === 'register'
          ? await registerAccount({
              fullName: values.fullName,
              username: values.username,
              email: values.email,
              password: values.password,
            })
          : await login({ email: values.email, password: values.password });
      setUser(session.user);
    } catch (caught) {
      const status = axiosStatus(caught);
      if (mode === 'signin' && status === 401) {
        setError(SIGN_IN_FAILURE);
      } else {
        setError(problemDetail(caught, 'Request failed'));
      }
    } finally {
      setBusy(false);
    }
  }

  async function handleSignOut() {
    setBusy(true);
    setError(null);
    try {
      await logout();
      setUser(null);
      setMode('signin');
    } catch (caught) {
      setError(problemDetail(caught, 'Request failed'));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="page">
      <header className="header">
        <p className="wordmark">Control Center</p>
      </header>
      <main className="main">
        <p className="tagline">Register or sign in to continue.</p>
        {!ready ? <p className="status">Loading session…</p> : null}
        {ready && user ? (
          <section className="card signed-in">
            <h1>Signed in as</h1>
            <p className="full-name">{user.fullName}</p>
            <p className="secondary">{user.email}</p>
            <p className="secondary">{user.username}</p>
            {error ? (
              <p className="problem" role="alert">
                {error}
              </p>
            ) : null}
            <button type="button" onClick={handleSignOut} disabled={busy}>
              {busy ? 'Processing...' : 'Sign out'}
            </button>
          </section>
        ) : null}
        {ready && !user ? (
          <AuthForm
            mode={mode}
            error={error}
            busy={busy}
            onModeChange={(next) => {
              setError(null);
              setMode(next);
            }}
            onSubmit={handleAuth}
          />
        ) : null}
      </main>
      <footer className="footer">Control Center Registration</footer>
    </div>
  );
}

function axiosStatus(error: unknown): number | undefined {
  if (typeof error === 'object' && error !== null && 'response' in error) {
    const response = (error as { response?: { status?: number } }).response;
    return response?.status;
  }
  return undefined;
}
