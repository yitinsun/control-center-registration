# Control Center Registration — guidelines

Brochure for the person on the page and for anyone reviewing the lab. It states why the registration page exists, the rules the design follows, and how to use the page. It does not add paths, status codes, or cookie names. Those stay in `.assets/SDD-Structure.txt`, `specs/contracts/openapi.yaml`, and `specs/`.

This brochure does not generate code.

## Contents

1. [Business purpose](#1-business-purpose)
2. [Design principles](#2-design-principles)
3. [How one session works](#3-how-one-session-works)
4. [User manual](#4-user-manual)
5. [What this version does not do](#5-what-this-version-does-not-do)

## 1. Business purpose

A person creates a Control Center account, signs in, and stays signed in across a page reload. The page shows the signed-in name. Sign out ends the refresh family cookie.

v1 is one Spring Boot process and one React page. The wire is JSON over HTTP. PostgreSQL is the system of record. The page does not own account state.

### Who it is for

| Reader | What they use the lab for |
| --- | --- |
| The person on the page | Register, sign in, reload, sign out. |
| Someone running the lab | Start local PostgreSQL, the backend on profile `local`, then the Vite page. |
| Someone reviewing the design | Dual-token auth, CSRF on cookie posts, hashed refresh tokens, generic login failures. |

### What a turn does

| Action | What you get |
| --- | --- |
| Open the page | The wordmark `Control Center`, the line `Register or sign in to continue.`, and the sign-in card. |
| Register with a new email | The signed-in card with the full name, email, and username. |
| Sign in | The same signed-in card. |
| Sign in with a bad password or a locked account | `Authentication failed`. The form stays on screen. |
| Reload while the refresh cookie is valid | The signed-in card returns without typing the password. |
| Sign out | The sign-in card returns. |

## 2. Design principles

1. **Access token in memory.** Lifetime 10 minutes. Never `localStorage`.
2. **Refresh token in an HttpOnly cookie.** Path `/api/v1/auth`. Rotated on every refresh. Reuse revokes the family.
3. **CSRF on unsafe methods.** `csrf.spa()`. The SPA sends `X-XSRF-TOKEN`.
4. **Same site.** Vite proxy locally. Production SPA and API share one site.
5. **Generic login failure.** Unknown email, bad password, disabled, and locked all look the same.
6. **Argon2id passwords.** 12 to 128 characters at registration.
7. **Legal paths only.** Auth routes, `/me`, the three health paths, and the signed Swagger paths. Any other path is **404**.
8. **Tests do not call Cloud SQL.** `mvn clean test` from `backend/` is the gate. JaCoCo line coverage must be at least 0.80.
9. **React starts after Gate 4.** A green `mvn clean test` from `backend/` means the backend is implemented. Then build the client. Page style follows [Control Center](https://www.controlcenter.com/).
10. **The browser calls relative URLs.** Locally, Vite proxies `/api` and `/actuator` to `http://localhost:8080`. A hosted page is served from the same origin as the API.

## 3. How one session works

```mermaid
flowchart TD
  open[Open the page] --> csrf[GET /api/v1/auth/csrf]
  csrf --> refresh[POST /api/v1/auth/refresh]
  refresh -->|200| signed[Signed-in card]
  refresh -->|401| form[Sign-in or register card]
  form -->|register 201 or login 200| signed
  signed --> reload[Reload]
  reload --> csrf
  signed --> logout[POST /api/v1/auth/logout]
  logout --> form
```

1. The page loads and calls `GET /api/v1/auth/csrf`, then `POST /api/v1/auth/refresh`.
2. Register or sign in sends the CSRF header. Success stores the access token in memory and shows the signed-in card.
3. A later **401** triggers one refresh. Concurrent callers wait.
4. Sign out revokes the refresh token and returns to the form.

| HTTP result | What the page shows |
| --- | --- |
| Register **201** or login **200** | Signed-in card with `fullName`, `email`, and `username`. |
| Login **401** | `Authentication failed`. |
| Register **409** or validation **400** | The problem `detail`. |
| Refresh **200** on startup | Signed-in card without typing a password. |
| Refresh **401** on startup | Sign-in card. |

A problem body is `application/problem+json` with `type`, `title`, `status`, and `detail`. The body must not contain a password, a JWT, a raw refresh token, or a secret value.

### Where the pieces sit

Local loop:

```mermaid
flowchart LR
  page[Vite page] --> proxy[Vite proxy]
  proxy --> api[registration backend :8080]
  api --> db[(Local PostgreSQL)]
```

Hosted shape:

```mermaid
flowchart LR
  browser[Browser] --> run[Cloud Run same-site service]
  run --> api[registration backend]
  api --> proxy[Cloud SQL Auth Proxy sidecar]
  proxy --> sql[(Cloud SQL PostgreSQL 18)]
  run --> secrets[Secret Manager]
```

The default profile reads `DB_URL`, `DB_USER`, `DB_PASSWORD`, and `JWT_SIGNING_KEY`. Do not copy those secret values into notes, tickets, or the audit log.

## 4. User manual

### 4.1 Before you open the page

Follow `README.md` for the start commands. In short, for the local loop:

1. Start local PostgreSQL and set `DB_PASSWORD` and `JWT_SIGNING_KEY`.
2. From `backend/`, start `mvn spring-boot:run -Dspring-boot.run.profiles=local`.
3. From `frontend/`, run `npm install` once if `node_modules` is missing, then `npm run dev`.
4. Open the Vite URL. The dev server proxies `/api` and `/actuator` to `http://localhost:8080`.
5. Local Swagger UI is `http://localhost:8080/swagger-ui.html`.

The hosted page is the Cloud Run URL in `README.md`. That revision serves the React build and the API together.

Stop the backend and the Vite process with Ctrl+C in their terminals.

### 4.2 How the screen is organized

One column, max **40rem**, on a champagne page. Temper-mint header and footer. Inter type.

1. Header: wordmark `Control Center`.
2. Line: `Register or sign in to continue.`
3. Sign-in card, register card, or signed-in card. Only one card is visible.
4. A problem line, only when a call fails.

### 4.3 Registering and signing in

1. Open the page. Use **Need an account? Register** to switch to the register card.
2. Register needs Full Name, Username, Work Email, and a password of at least 12 characters.
3. Press **Register Account** or **Sign In**.
4. On success, the signed-in card shows the full name.

### 4.4 Reloading and signing out

1. Reload the page. A live refresh cookie restores the signed-in card.
2. Press **Sign out**. The sign-in card returns.

### 4.5 When the page looks stuck

| What you see | What to do |
| --- | --- |
| The form submits and nothing happens | Confirm the backend is listening on port 8080, then submit again. |
| Vite `ECONNREFUSED` | The backend is down. Start it, then reload the Vite page. |
| `Authentication failed` | Check the email and password. A locked account uses the same line. |
| A **409** detail | That email or username is already registered. Sign in, or use a new pair. |
| Swagger UI says it failed to load remote configuration | `GET /v3/api-docs/swagger-config` must return **200**. |
| Port 8080 already in use | Stop the backend that is already listening, then start one process. |
| The hosted page is blank | The SPA assets must load from the same Cloud Run origin. Hard-refresh after a new revision. |

## 5. What this version does not do

- No password reset, email verification, OAuth, or MFA.
- No admin user list.
- No tokens in `localStorage` or `sessionStorage`.
- No CSRF disabled.
- No live Cloud SQL calls in `mvn clean test`.
- No second authenticated product page beyond the signed-in panel.

Paths and fields: `specs/contracts/openapi.yaml`. Page behavior: `specs/frontend/PRD.md` and `specs/frontend/DESIGN.md`. Words: `specs/domain/glossary.md`.
