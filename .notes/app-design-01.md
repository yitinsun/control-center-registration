# Control Center Registration

A registration and login service for Control Center, deployed on Google Cloud. The React client talks to a Spring Boot API. PostgreSQL on Cloud SQL is the system of record for users, refresh-token families, and auth audit events.

The browser never stores tokens in `localStorage` or `sessionStorage`. A short-lived access token stays in JavaScript memory. A rotating refresh token stays in an `HttpOnly`, `Secure`, `SameSite=Strict` cookie scoped to the auth endpoints. Cookie-backed `POST` requests also carry a CSRF header.

## Stack

| Part | Choice |
| --- | --- |
| Backend | Java 21, Spring Boot 4.2.1, Spring Security 7.2.1, Maven |
| Database | Cloud SQL for PostgreSQL 18 (Cloud SQL default). PostgreSQL 19 is Preview on Cloud SQL |
| Migrations | Flyway |
| Frontend | Node.js 24, React 19.3, TypeScript 7.1, Vite 8.4, Axios 1.23.0 |
| Secrets | Secret Manager for the JWT signing key and the Cloud SQL password |
| Password hashing | Argon2id, 19 MiB memory, 2 iterations, parallelism 1 (`org.bouncycastle:bcprov-jdk18on`) |

Local development serves the API through the Vite proxy so the browser sees one origin (`http://localhost:5173`). Production puts the React app and the API on the same site: one HTTPS origin, or two hosts under one registrable domain behind a load balancer. Separate `*.run.app` hosts are cross-site, because `run.app` is a public suffix, and `SameSite=Strict` cookies would not be sent.

## 1. System Architecture and Auth Flow

```text
[ React 19 (Vite 8 + TypeScript) ]
   |  Access token in memory only
   |  Vite proxy / same-site origin so cookies and the CSRF cookie are first-party
   |  Axios: withCredentials, withXSRFToken, 401 -> single /auth/refresh
   v
[ Spring Boot 4.2.1 / Spring Security 7.2.1 ]
   |  SecurityFilterChain, csrf.spa(), CORS allow-list, security headers
   |  JwtAuthenticationFilter validates the Bearer access token
   |  AuthService: Argon2id, refresh rotation, reuse detection, audit events
   v
[ Cloud SQL for PostgreSQL 18 ]
   users, refresh_tokens (SHA-256 of the raw token), auth_audit_logs
```

1. The SPA loads and calls `GET /api/v1/auth/csrf`. Spring Security writes the `XSRF-TOKEN` cookie.
2. Register or login sends `X-XSRF-TOKEN`. On success the API returns a JSON access token (10 minutes) and sets `cc_refresh_token`.
3. API calls send `Authorization: Bearer <access token>`. The refresh cookie is not sent on those paths.
4. A `401` triggers one `POST /api/v1/auth/refresh`. Concurrent callers wait on that single refresh. The server rotates the refresh token and sets a new cookie.
5. A full page reload loses the access token. The SPA calls `/auth/refresh` once at startup and restores the session when the cookie is still valid.
6. Logout revokes the current refresh token and clears the cookie.

Access tokens are JWTs signed with HMAC-SHA-256. The signing key is at least 256 bits and comes from Secret Manager. Refresh tokens are 256-bit values from `SecureRandom`, encoded as Base64URL. PostgreSQL stores only the SHA-256 hex digest of each refresh token.

## 2. PostgreSQL Schema (`V1__init_auth_schema.sql`)

`gen_random_uuid()` is in core PostgreSQL. `pgcrypto` is not required.

```sql
CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email           VARCHAR(255) NOT NULL UNIQUE,
    username        VARCHAR(100) NOT NULL UNIQUE,
    password_hash   VARCHAR(255) NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    role            VARCHAR(50)  NOT NULL DEFAULT 'ROLE_USER',
    enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
    failed_attempts INT          NOT NULL DEFAULT 0,
    locked_until    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE refresh_tokens (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash      CHAR(64)     NOT NULL UNIQUE,
    family_id       UUID         NOT NULL,
    expires_at      TIMESTAMPTZ  NOT NULL,
    family_expires_at TIMESTAMPTZ NOT NULL,
    revoked         BOOLEAN      NOT NULL DEFAULT FALSE,
    replaced_by     UUID         REFERENCES refresh_tokens(id),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_tokens_family ON refresh_tokens(family_id);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens(user_id);

CREATE TABLE auth_audit_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID         REFERENCES users(id) ON DELETE SET NULL,
    email_attempted VARCHAR(255),
    event_type      VARCHAR(50)  NOT NULL,
    ip_address      VARCHAR(45),
    user_agent      TEXT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
```

`event_type` is one of `REGISTER`, `LOGIN_SUCCESS`, `LOGIN_FAILURE`, `TOKEN_REFRESH`, `TOKEN_REUSE_DETECTED`, `LOGOUT`, `ACCOUNT_LOCKED`.

Each refresh token expires 7 days after it is issued. `family_expires_at` is copied from the login or registration that created the family and is an absolute cap: rotation does not extend the family past that timestamp. A successful login resets `failed_attempts` to 0 and clears `locked_until`.

## 3. Spring Boot Backend

### 3.1 Security Configuration (`SecurityConfig.java`)

Cookie-backed refresh and logout need CSRF protection. Spring Security 7 configures the SPA cookie pattern with `csrf.spa()`: it stores the token in a JavaScript-readable `XSRF-TOKEN` cookie, accepts the raw value in `X-XSRF-TOKEN`, loads the token on each request, and issues a fresh cookie after login and logout. Disabling CSRF and relying on `SameSite=Strict` alone leaves a gap for same-site requests.

The access token is a Bearer header, so business API calls are not cookie-authenticated. CSRF still applies to every unsafe method, including those calls, and the SPA sends the header on all of them.

```java
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthFilter) {
        this.jwtAuthFilter = jwtAuthFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
            .csrf(csrf -> csrf.spa())
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(headers -> headers
                .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'"))
                .frameOptions(HeadersConfigurer.FrameOptionsConfig::deny)
                .contentTypeOptions(Customizer.withDefaults())
                .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).preload(true))
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/api/v1/auth/csrf",
                    "/api/v1/auth/register",
                    "/api/v1/auth/login",
                    "/api/v1/auth/refresh",
                    "/api/v1/auth/logout"
                ).permitAll()
                .requestMatchers("/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness").permitAll()
                .requestMatchers("/api/v1/control-center/**").authenticated()
                .anyRequest().denyAll()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, e) -> res.sendError(HttpServletResponse.SC_UNAUTHORIZED))
            )
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
            .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new Argon2PasswordEncoder(16, 32, 1, 19456, 2);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:5173"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-XSRF-TOKEN"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
```

Production replaces the CORS origin with the public HTTPS origin from configuration. With the Vite proxy or a same-origin deploy, browser calls are first-party and CORS is unused; the allow-list remains as a backstop.

`GET /api/v1/auth/csrf` returns `204 No Content`. Its only job is to let `csrf.spa()` write `XSRF-TOKEN`.

### 3.2 DTOs

Controllers bind request records, not JPA entities. Passwords are 12 to 128 characters. Argon2id has no 72-byte truncation limit.

```java
public record RegisterRequest(
    @NotBlank @Size(min = 2, max = 150) String fullName,
    @NotBlank @Pattern(regexp = "^[a-zA-Z0-9._-]{3,30}$") String username,
    @NotBlank @Email @Size(max = 255) String email,
    @NotBlank @Size(min = 12, max = 128) String password
) {}

public record LoginRequest(
    @NotBlank @Email String email,
    @NotBlank @Size(max = 128) String password
) {}

public record AuthResponse(
    String accessToken,
    long expiresInSeconds,
    UserSummary user
) {
    public record UserSummary(UUID id, String email, String username, String fullName, String role) {}
}
```

Login does not apply the registration minimum length. A failed login always returns the same `401` Problem Detail, whether the email is unknown, the password is wrong, or the account is locked. Registration may return `409 Conflict` for a duplicate email or username.

### 3.3 Authentication Controller (`AuthController.java`)

The JSON body carries the access token. The raw refresh token is written only as a cookie.

```java
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final boolean cookieSecure;

    public AuthController(
            AuthService authService,
            @Value("${app.auth.cookie-secure:true}") boolean cookieSecure) {
        this.authService = authService;
        this.cookieSecure = cookieSecure;
    }

    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf() {
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpReq,
            HttpServletResponse httpRes) {
        var result = authService.register(request, httpReq.getRemoteAddr(), httpReq.getHeader("User-Agent"));
        addRefreshTokenCookie(httpRes, result.rawRefreshToken(), Duration.ofDays(7));
        return ResponseEntity.status(HttpStatus.CREATED).body(result.authResponse());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpReq,
            HttpServletResponse httpRes) {
        var result = authService.login(request, httpReq.getRemoteAddr(), httpReq.getHeader("User-Agent"));
        addRefreshTokenCookie(httpRes, result.rawRefreshToken(), Duration.ofDays(7));
        return ResponseEntity.ok(result.authResponse());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @CookieValue(name = "cc_refresh_token", required = false) String refreshToken,
            HttpServletRequest httpReq,
            HttpServletResponse httpRes) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        var result = authService.rotateRefreshToken(
                refreshToken, httpReq.getRemoteAddr(), httpReq.getHeader("User-Agent"));
        addRefreshTokenCookie(httpRes, result.rawRefreshToken(), Duration.ofDays(7));
        return ResponseEntity.ok(result.authResponse());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = "cc_refresh_token", required = false) String refreshToken,
            HttpServletResponse httpRes) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            authService.revokeToken(refreshToken);
        }
        addRefreshTokenCookie(httpRes, "", Duration.ZERO);
        return ResponseEntity.noContent().build();
    }

    private void addRefreshTokenCookie(HttpServletResponse response, String token, Duration maxAge) {
        ResponseCookie cookie = ResponseCookie.from("cc_refresh_token", token)
            .httpOnly(true)
            .secure(cookieSecure)
            .sameSite("Strict")
            .path("/api/v1/auth")
            .maxAge(maxAge)
            .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
```

`app.auth.cookie-secure` stays `true` on HTTPS. Set it to `false` only for non-localhost HTTP. Chrome treats `http://localhost` as a secure context and will store a `Secure` cookie there.

The cookie path `/api/v1/auth` keeps the refresh token off `/api/v1/control-center/**`.

### 3.4 Auth Service Behavior

`AuthService.register` hashes the password with Argon2id, inserts the user, creates a refresh-token family, and writes `REGISTER`.

`AuthService.login` loads the user by email. An unknown email still runs a dummy Argon2id verification so the response time does not reveal whether the account exists. After 5 consecutive failures the account is locked for 15 minutes (`locked_until`). A successful login resets the counter. Failures write `LOGIN_FAILURE`; success writes `LOGIN_SUCCESS`.

`AuthService.rotateRefreshToken` hashes the presented token and loads the row `FOR UPDATE`:

1. Missing, expired, or past `family_expires_at`: reject with `401`.
2. `revoked = true`: revoke every row with that `family_id`, write `TOKEN_REUSE_DETECTED`, reject with `401`.
3. Otherwise insert the successor in the same family, mark the presented row revoked, set `replaced_by`, write `TOKEN_REFRESH`, and return a new access token plus the new raw refresh token.

The row lock makes two concurrent refresh calls with the same token serialize. The second call then sees `revoked = true` and trips reuse detection. The SPA already queues concurrent `401`s behind one refresh, which avoids that false positive in the normal client.

`JwtAuthenticationFilter` reads `Authorization: Bearer`, verifies signature, expiry, issuer, and audience, and sets the security context. It does not read the refresh cookie.

## 4. React Frontend

### 4.1 Vite Proxy

```ts
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
});
```

`VITE_API_URL` defaults to `/api/v1`. The browser origin is the Vite origin, so `document.cookie` can read `XSRF-TOKEN`. A SPA on `http://localhost:5173` that calls `http://localhost:8080` directly cannot read that cookie, and Axios would send no CSRF header.

### 4.2 Axios Client (`src/api/apiClient.ts`)

Axios 1.23.0 is required. `withXSRFToken` must be the boolean `true`. Axios 1.15.1 and later ignore a truthy non-boolean value (CVE-2026-42042).

```typescript
import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios';

let inMemoryAccessToken: string | null = null;
let isRefreshing = false;
let failedQueue: Array<{ resolve: (token: string) => void; reject: (err: unknown) => void }> = [];

export const setAccessToken = (token: string | null) => {
  inMemoryAccessToken = token;
};

export const getAccessToken = () => inMemoryAccessToken;

const processQueue = (error: unknown, token: string | null = null) => {
  failedQueue.forEach(({ resolve, reject }) => {
    if (error) reject(error);
    else if (token) resolve(token);
    else reject(new Error('Refresh completed without an access token'));
  });
  failedQueue = [];
};

export const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_URL ?? '/api/v1',
  withCredentials: true,
  withXSRFToken: true,
  xsrfCookieName: 'XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
  headers: { 'Content-Type': 'application/json' },
});

apiClient.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  if (inMemoryAccessToken && config.headers) {
    config.headers.Authorization = `Bearer ${inMemoryAccessToken}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const originalRequest = error.config as (InternalAxiosRequestConfig & { _retry?: boolean }) | undefined;
    if (!originalRequest) {
      return Promise.reject(error);
    }

    const url = originalRequest.url ?? '';
    if (error.response?.status === 401 && !originalRequest._retry && !url.includes('/auth/')) {
      if (isRefreshing) {
        return new Promise((resolve, reject) => {
          failedQueue.push({
            resolve: (token) => {
              originalRequest.headers.Authorization = `Bearer ${token}`;
              resolve(apiClient(originalRequest));
            },
            reject,
          });
        });
      }

      originalRequest._retry = true;
      isRefreshing = true;

      try {
        const { data } = await apiClient.post('/auth/refresh');
        setAccessToken(data.accessToken);
        processQueue(null, data.accessToken);
        originalRequest.headers.Authorization = `Bearer ${data.accessToken}`;
        return apiClient(originalRequest);
      } catch (refreshError) {
        processQueue(refreshError, null);
        setAccessToken(null);
        return Promise.reject(refreshError);
      } finally {
        isRefreshing = false;
      }
    }

    return Promise.reject(error);
  }
);

export async function bootstrapSession(): Promise<void> {
  await apiClient.get('/auth/csrf');
  try {
    const { data } = await apiClient.post('/auth/refresh');
    setAccessToken(data.accessToken);
  } catch {
    setAccessToken(null);
  }
}
```

Call `bootstrapSession()` once when the app starts. After login or logout, call `GET /auth/csrf` again so the SPA holds the fresh `XSRF-TOKEN` that Spring Security issues.

### 4.3 Registration and Login Form (`src/components/AuthForm.tsx`)

The form validates on the client, then maps RFC 9457 Problem Detail fields (`detail`, `title`) from the API. It does not read a `message` property.

```tsx
import { FormEvent, useState } from 'react';
import { apiClient, setAccessToken } from '../api/apiClient';

interface AuthFormProps {
  mode: 'login' | 'register';
  onSuccess: (user: { id: string; email: string; username: string; fullName: string; role: string }) => void;
}

interface ProblemDetail {
  title?: string;
  detail?: string;
  status?: number;
}

function problemMessage(error: unknown, fallback: string): string {
  if (typeof error === 'object' && error !== null && 'response' in error) {
    const data = (error as { response?: { data?: ProblemDetail } }).response?.data;
    if (data?.detail) return data.detail;
    if (data?.title) return data.title;
  }
  return fallback;
}

export function AuthForm({ mode, onSuccess }: AuthFormProps) {
  const [form, setForm] = useState({ fullName: '', username: '', email: '', password: '' });
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);

    if (mode === 'register') {
      if (form.fullName.trim().length < 2) {
        setError('Full name must be at least 2 characters.');
        return;
      }
      if (!/^[a-zA-Z0-9._-]{3,30}$/.test(form.username)) {
        setError('Username must be 3 to 30 letters, digits, dots, underscores, or hyphens.');
        return;
      }
      if (form.password.length < 12) {
        setError('Password must be at least 12 characters.');
        return;
      }
    }
    if (!form.email || !form.password) {
      setError('Email and password are required.');
      return;
    }

    setLoading(true);
    try {
      const endpoint = mode === 'register' ? '/auth/register' : '/auth/login';
      const payload = mode === 'register' ? form : { email: form.email, password: form.password };
      const { data } = await apiClient.post(endpoint, payload);
      setAccessToken(data.accessToken);
      await apiClient.get('/auth/csrf');
      onSuccess(data.user);
    } catch (err: unknown) {
      const status = typeof err === 'object' && err !== null && 'response' in err
        ? (err as { response?: { status?: number } }).response?.status
        : undefined;
      if (status === 409) {
        setError(problemMessage(err, 'That email or username is already registered.'));
      } else {
        setError(problemMessage(err, 'Authentication failed. Please verify your credentials.'));
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <form onSubmit={handleSubmit} noValidate className="auth-form">
      <h2>{mode === 'register' ? 'Create Control Center Account' : 'Control Center Sign In'}</h2>

      {mode === 'register' && (
        <>
          <label>
            Full Name
            <input
              type="text"
              autoComplete="name"
              required
              value={form.fullName}
              onChange={(e) => setForm({ ...form, fullName: e.target.value })}
            />
          </label>
          <label>
            Username
            <input
              type="text"
              autoComplete="username"
              required
              value={form.username}
              onChange={(e) => setForm({ ...form, username: e.target.value })}
            />
          </label>
        </>
      )}

      <label>
        Work Email
        <input
          type="email"
          autoComplete="email"
          required
          value={form.email}
          onChange={(e) => setForm({ ...form, email: e.target.value })}
        />
      </label>
      <label>
        Password
        <input
          type="password"
          autoComplete={mode === 'register' ? 'new-password' : 'current-password'}
          required
          minLength={mode === 'register' ? 12 : undefined}
          value={form.password}
          onChange={(e) => setForm({ ...form, password: e.target.value })}
        />
      </label>

      {error && <div role="alert" className="error-banner">{error}</div>}

      <button type="submit" disabled={loading}>
        {loading ? 'Processing...' : mode === 'register' ? 'Register Account' : 'Sign In'}
      </button>
    </form>
  );
}
```

Login failures use one generic message, including when the account is locked.

## 5. Production Readiness

| Concern | Practice |
| --- | --- |
| Secrets | JWT signing key and Cloud SQL password live in Secret Manager. `application.yml` holds no secret values. |
| HTTPS | Terminate TLS at the load balancer or Cloud Run. Set HSTS. Keep `Secure` cookies. |
| Same site | Serve the SPA and the API on one site so `SameSite=Strict` and the CSRF cookie work. |
| Rate limiting | Limit `POST /api/v1/auth/login` and `POST /api/v1/auth/register` with Bucket4j or Cloud Armor. |
| Errors | `@RestControllerAdvice` returns RFC 9457 `ProblemDetail` (`application/problem+json`) with no stack traces. |
| Health | Cloud Run probes use `/actuator/health/liveness` and `/actuator/health/readiness`. Readiness checks Cloud SQL. |
| Migrations | Run Flyway before new revisions receive traffic. |
| Audit | Persist auth events with IP and user agent. Alert on `TOKEN_REUSE_DETECTED` and `ACCOUNT_LOCKED`. |
| Token lifetime | Access token 10 minutes. Refresh token 7 days. Family absolute expiry 7 days from login. |
