import { type FormEvent, useState } from 'react';

export type AuthMode = 'signin' | 'register';

export type AuthFormValues = {
  fullName: string;
  username: string;
  email: string;
  password: string;
};

type AuthFormProps = {
  mode: AuthMode;
  error: string | null;
  busy: boolean;
  onModeChange: (mode: AuthMode) => void;
  onSubmit: (values: AuthFormValues) => void;
};

const USERNAME_PATTERN = /^[a-zA-Z0-9._-]{3,30}$/;
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function validateAuthForm(mode: AuthMode, values: AuthFormValues): string | null {
  const email = values.email.trim();
  if (!EMAIL_PATTERN.test(email) || email.length > 255) {
    return 'Enter a valid work email.';
  }
  if (values.password.length === 0 || values.password.length > 128) {
    return 'Enter a password of at most 128 characters.';
  }
  if (mode === 'signin') {
    return null;
  }
  const fullName = values.fullName.trim();
  if (fullName.length < 2 || fullName.length > 150) {
    return 'Full name must be 2 to 150 characters.';
  }
  if (!USERNAME_PATTERN.test(values.username.trim())) {
    return 'Username must be 3 to 30 letters, numbers, dots, underscores, or hyphens.';
  }
  if (values.password.length < 12) {
    return 'Password must be at least 12 characters.';
  }
  return null;
}

export default function AuthForm({ mode, error, busy, onModeChange, onSubmit }: AuthFormProps) {
  const [fullName, setFullName] = useState('');
  const [username, setUsername] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [localError, setLocalError] = useState<string | null>(null);

  const title = mode === 'register' ? 'Create Control Center Account' : 'Control Center Sign In';
  const submitLabel = busy ? 'Processing...' : mode === 'register' ? 'Register Account' : 'Sign In';
  const switchLabel = mode === 'register' ? 'Already have an account? Sign in' : 'Need an account? Register';
  const shownError = localError ?? error;

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = { fullName, username, email, password };
    const validationError = validateAuthForm(mode, values);
    if (validationError) {
      setLocalError(validationError);
      return;
    }
    setLocalError(null);
    onSubmit({
      fullName: fullName.trim(),
      username: username.trim(),
      email: email.trim(),
      password,
    });
  }

  return (
    <form className="card" onSubmit={handleSubmit} noValidate>
      <h1>{title}</h1>
      {mode === 'register' ? (
        <>
          <label htmlFor="fullName">Full Name</label>
          <input
            id="fullName"
            name="fullName"
            autoComplete="name"
            value={fullName}
            onChange={(event) => setFullName(event.target.value)}
          />
          <label htmlFor="username">Username</label>
          <input
            id="username"
            name="username"
            autoComplete="username"
            value={username}
            onChange={(event) => setUsername(event.target.value)}
          />
        </>
      ) : null}
      <label htmlFor="email">Work Email</label>
      <input
        id="email"
        name="email"
        type="email"
        autoComplete="email"
        value={email}
        onChange={(event) => setEmail(event.target.value)}
      />
      <label htmlFor="password">Password</label>
      <input
        id="password"
        name="password"
        type="password"
        autoComplete={mode === 'register' ? 'new-password' : 'current-password'}
        value={password}
        onChange={(event) => setPassword(event.target.value)}
      />
      {shownError ? (
        <p className="problem" role="alert">
          {shownError}
        </p>
      ) : null}
      <button type="submit" disabled={busy}>
        {submitLabel}
      </button>
      <p>
        <button
          type="button"
          className="link"
          onClick={() => {
            setLocalError(null);
            onModeChange(mode === 'register' ? 'signin' : 'register');
          }}
        >
          {switchLabel}
        </button>
      </p>
    </form>
  );
}
