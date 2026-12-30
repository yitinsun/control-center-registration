# Product Requirement Document (PRD): Control Center Registration

## 1. Executive Summary and Objective

Build a stateless **Control Center Registration** service. A person creates an account, signs in, and stays signed in through a rotating refresh cookie. Cloud SQL for PostgreSQL is the system of record. The React client is specified under `specs/frontend/` and is not part of this backend PRD.

v1 is one Spring Boot process. It keeps no HTTP session. The access token is a short-lived JWT. The refresh token is an opaque value stored only as a SHA-256 digest.

**Out of v1 (re-plan if requested later):** password reset, email verification, OAuth or OIDC login, multi-factor authentication, admin user management, Swagger UI, and any HTTP path not named below.

The service is designed for Google Cloud: Cloud SQL, Secret Manager, and Cloud Run or a load-balanced same-site host. This repository does not create those cloud resources.

## 2. Functional Requirements

### 2.1 CSRF bootstrap

* **Endpoint:** `GET /api/v1/auth/csrf`
* **Success:** **204 No Content**. Spring Security writes the `XSRF-TOKEN` cookie.
* Unsafe methods on every path require header `X-XSRF-TOKEN` matching that cookie.

### 2.2 Register

* **Endpoint:** `POST /api/v1/auth/register`
* **Body:**

```json
{
  "fullName": "Ada Lovelace",
  "username": "ada.lovelace",
  "email": "ada@example.com",
  "password": "twelve-chars!"
}
```

* `fullName` is 2..150 characters.
* `username` matches `^[a-zA-Z0-9._-]{3,30}$`.
* `email` is a valid email, at most 255 characters. The service stores email trimmed and lowercased.
* `password` is 12..128 characters.
* **Success (`201 Created`):** JSON `AuthResponse`. Header `Set-Cookie` writes `cc_refresh_token`.
* **409 Conflict** when the email or username is already registered.
* **400** when the body fails validation.
* **429** when the register rate limit is exceeded.

### 2.3 Login

* **Endpoint:** `POST /api/v1/auth/login`
* **Body:**

```json
{
  "email": "ada@example.com",
  "password": "twelve-chars!"
}
```

* Login does not apply the registration minimum password length. Email is at most 255 characters. Password is at most 128 characters. The service looks up email trimmed and lowercased.
* **Success (`200 OK`):** the same `AuthResponse` shape as register, plus the refresh cookie.
* **401 Unauthorized** with one generic Problem Detail when the email is unknown, the password is wrong, the account is disabled, or the account is locked. The body must not say which of those happened.
* **429** when the login rate limit is exceeded.

### 2.4 AuthResponse

```json
{
  "accessToken": "<jwt>",
  "expiresInSeconds": 600,
  "user": {
    "id": "6f1c0b3e-1d2a-4c55-9a10-0e5b2a7c4d11",
    "email": "ada@example.com",
    "username": "ada.lovelace",
    "fullName": "Ada Lovelace",
    "role": "ROLE_USER"
  }
}
```

The raw refresh token is never in the JSON body.

### 2.5 Refresh

* **Endpoint:** `POST /api/v1/auth/refresh`
* The refresh token is read from cookie `cc_refresh_token`. There is no JSON body.
* **Success (`200 OK`):** a new access token, the user summary, and a rotated refresh cookie.
* **401** when the cookie is missing, unknown, expired, past the family absolute expiry, or already revoked. A revoked token also revokes the whole family.

### 2.6 Logout

* **Endpoint:** `POST /api/v1/auth/logout`
* Revokes the presented refresh token when the cookie is present.
* Clears `cc_refresh_token`.
* **Success:** **204 No Content**. A missing cookie still returns **204**.

### 2.7 Current user

* **Endpoint:** `GET /api/v1/control-center/me`
* Requires `Authorization: Bearer <accessToken>`.
* **200** with the `user` object from `AuthResponse`.
* **401** when the Bearer token is missing, expired, or invalid.

### 2.8 Errors

Client errors use `application/problem+json` (RFC 9457) with `type`, `title`, `status`, and `detail`. `type` is `about:blank`. Validation failures are **400** with `detail` `Validation failed`. Duplicate registration is **409** with `detail` `Email or username is already registered`. Login, refresh, and current-user auth failures are **401** with `detail` `Authentication failed`. Missing or invalid CSRF is **403** with `detail` `CSRF token missing or invalid`. Rate limits are **429** with `detail` `Too many requests`. An unknown path is **404** with `detail` `Not found`.

Problem bodies must not contain a password, a raw refresh token, a JWT, or a secret value.

### 2.9 Health

* `GET /actuator/health`
* `GET /actuator/health/liveness` reports the process only.
* `GET /actuator/health/readiness` also checks Cloud SQL.

## 3. Non-Functional Requirements

* Any replica can serve every named route. Session state lives in PostgreSQL, not in process memory.
* The JWT signing key and the database password come from Secret Manager. `application.yml` holds placeholders only.
* Access token lifetime is 10 minutes. Each refresh token lives 7 days. The refresh family has an absolute expiry of 7 days from login or registration. Rotation does not extend that family cap.
* After 5 consecutive failed logins the account is locked for 15 minutes. A successful login resets the counter.
* Structured JSON logs may include user id. They must not include passwords, raw tokens, or secret values.
* Custom metrics are only `auth.register.success`, `auth.login.success`, `auth.login.failure`, and `auth.refresh.reuse`, with no per-user dimension.
* Local development serves the SPA and the API on one origin through the Vite proxy. Production serves them on one site so `SameSite=Strict` cookies are sent.
