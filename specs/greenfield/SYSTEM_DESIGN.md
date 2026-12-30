# System design: Control Center Registration

Binding for Stage 3. HTTP status codes and bodies are in `PRD.md` and `specs/contracts/openapi.yaml`. Planned class names are in `.assets/backend-frontend.txt`.

## 1. Process

One stateless Spring Boot process. No HTTP session. No in-memory user map, token map, or lock map. Users, refresh-token families, and audit rows live in PostgreSQL.

The access token stays in the client. The server validates it on each request and does not store it.

## 2. PostgreSQL

Cloud SQL for PostgreSQL 18. Flyway migration `V1__init_auth_schema.sql`. `gen_random_uuid()` is in core PostgreSQL.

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
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id           UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash        CHAR(64)     NOT NULL UNIQUE,
    family_id         UUID         NOT NULL,
    expires_at        TIMESTAMPTZ  NOT NULL,
    family_expires_at TIMESTAMPTZ  NOT NULL,
    revoked           BOOLEAN      NOT NULL DEFAULT FALSE,
    replaced_by       UUID         REFERENCES refresh_tokens(id),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW()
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

Store email trimmed and lowercased. Username is stored as submitted and is unique as stored. Store only the SHA-256 hex digest of a refresh token. Never store the raw cookie value.

H2 does not accept the PostgreSQL alias `TIMESTAMPTZ`. Keep `V1__init_auth_schema.sql` for PostgreSQL. Gate 4 sets `spring.flyway.locations=classpath:db/migration-h2` and applies this test file:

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
    locked_until    TIMESTAMP WITH TIME ZONE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE refresh_tokens (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id           UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash        CHAR(64)     NOT NULL UNIQUE,
    family_id         UUID         NOT NULL,
    expires_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    family_expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked           BOOLEAN      NOT NULL DEFAULT FALSE,
    replaced_by       UUID         REFERENCES refresh_tokens(id),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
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
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);
```

## 3. Tokens and cookies

* Access token: JWT, HMAC-SHA-256, lifetime 10 minutes. Claims: `sub` (user id), `email`, `role`, `iss`, `aud`, `exp`. Signing key from `JWT_SIGNING_KEY`, at least 256 bits. Issue and verify with Nimbus `NimbusJwtEncoder` and `NimbusJwtDecoder.withSecretKey`. Do not set `spring.security.oauth2.resourceserver.jwt.issuer-uri`.
* Refresh token: 256-bit `SecureRandom`, Base64URL. Cookie name `cc_refresh_token`. Flags: `HttpOnly`, `Secure`, `SameSite=Strict`, `Path=/api/v1/auth`, `Max-Age` 7 days.
* Logout clears that cookie with the same name, path, `HttpOnly`, `Secure`, and `SameSite`, and `Max-Age` 0.
* `app.auth.cookie-secure` defaults to `true`. Set it false only for non-localhost HTTP. Gate 4 talks HTTP to a random port, so `backend/src/test/resources/application.yml` sets `app.auth.cookie-secure` to `false`.
* CSRF cookie: `XSRF-TOKEN`, readable by JavaScript. Header: `X-XSRF-TOKEN`. Configured with `csrf.spa()`.

The refresh cookie path keeps that cookie off `/api/v1/control-center/**`.

## 4. Auth flows

### 4.1 Register

Hash the password with Argon2id (`salt 16`, `hash 32`, `parallelism 1`, `memory 19456`, `iterations 2`). Insert the user. Create a refresh-token family with `family_expires_at` 7 days ahead. Write `REGISTER`. Return **201** and set the cookie.

A unique-constraint failure on email or username is **409**.

### 4.2 Login

Load the user by email after trim and lowercase. An unknown email still runs a dummy Argon2id verification against a hash created once at process start. If `locked_until` is in the future, or `enabled` is false, return the same **401** as a bad password. A locked or disabled login does not increment `failed_attempts`.

Audit rows store `ip_address` from `HttpServletRequest.getRemoteAddr()` and `user_agent` from the `User-Agent` header. Rate-limit buckets use that same client IP.

On password mismatch: increment `failed_attempts`. At 5 failures set `locked_until` 15 minutes ahead, write `ACCOUNT_LOCKED` and `LOGIN_FAILURE`, return **401**.

On success: reset `failed_attempts` to 0, clear `locked_until`, create a new refresh family, write `LOGIN_SUCCESS`, return **200**.

### 4.3 Refresh rotation

Hash the presented cookie and load the row `FOR UPDATE`:

1. Missing, expired, or past `family_expires_at`: **401**.
2. `revoked = true`: revoke every row with that `family_id`, write `TOKEN_REUSE_DETECTED`, **401**.
3. Otherwise insert the successor in the same family, copy `family_expires_at`, mark the presented row revoked, set `replaced_by`, write `TOKEN_REFRESH`, return **200** with a new access token and cookie.

The successor `expires_at` is 7 days ahead, and not later than `family_expires_at`.

### 4.4 Logout

If the cookie is present, revoke that token hash and write `LOGOUT`. Always clear the cookie. Return **204**.

### 4.5 Current user

`JwtAuthenticationFilter` reads `Authorization: Bearer`, verifies signature, expiry, issuer, and audience, and sets the security context. It does not read the refresh cookie. `GET /api/v1/control-center/me` returns the authenticated user summary.

## 5. Security filter chain

* `csrf.spa()`
* CORS allow-list from `app.cors.allowed-origins`. Local origin `http://localhost:5173`. Credentials allowed. Allowed headers: `Authorization`, `Content-Type`, `X-XSRF-TOKEN`.
* Session policy `STATELESS`
* Permit: `/api/v1/auth/csrf`, `/api/v1/auth/register`, `/api/v1/auth/login`, `/api/v1/auth/refresh`, `/api/v1/auth/logout`, `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`
* Authenticated: `/api/v1/control-center/me`
* Any other path: **404**, including `GET /api/v1/unknown`. Do not answer an unknown path with **401**.
* Headers: CSP `default-src 'self'`, frame deny, content-type options, HSTS
* Missing or invalid CSRF on an unsafe method: **403** Problem Detail

Rate-limit `POST /api/v1/auth/login` and `POST /api/v1/auth/register` with Bucket4j in process. Each of those two routes allows 10 requests per minute per client IP. Excess returns **429**.

## 6. Configuration

`application.yml` placeholders:

```yaml
spring:
  datasource:
    url: ${DB_URL}
    username: ${DB_USER}
    password: ${DB_PASSWORD}
  jpa:
    hibernate:
      ddl-auto: none
    open-in-view: false
app:
  auth:
    jwt-signing-key: ${JWT_SIGNING_KEY}
    jwt-issuer: control-center-registration
    jwt-audience: control-center
    cookie-secure: true
  cors:
    allowed-origins: http://localhost:5173
```

Also `spring.threads.virtual.enabled=true`, `spring.main.keep-alive=true`, `server.shutdown=graceful`, `spring.lifecycle.timeout-per-shutdown-phase=30s`.

Health groups:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health
  endpoint:
    health:
      probes:
        enabled: true
      group:
        liveness:
          include: livenessState
        readiness:
          include: readinessState,db
```

Readiness checks the datasource. Liveness does not.

Secret Manager holds the values of `JWT_SIGNING_KEY` and `DB_PASSWORD`. The process reads them from the environment. Do not log those values.

## 7. Metrics and logs

JSON logs on stdout. Fields may include user id. Counters, with fixed names and no id dimensions:

* `auth.register.success`
* `auth.login.success`
* `auth.login.failure`
* `auth.refresh.reuse`
