# Control Center Registration — guidelines

Brochure for the person on the page and for anyone reviewing the lab. It states why the registration page exists, the rules the design follows, and how to use the page. It does not add paths, status codes, or cookie names. Those stay in `.assets/SDD-Structure.txt`, `specs/contracts/openapi.yaml`, and `specs/`.

This brochure does not generate code.

## 1. Business purpose

A person creates a Control Center account, signs in, and stays signed in across a page reload. The page shows the signed-in name. Sign out ends the refresh family cookie.

v1 is one Spring Boot process and one React page. The wire is JSON over HTTP. PostgreSQL is the system of record. The page does not own account state.

### Who it is for

| Reader | What they use the lab for |
| --- | --- |
| The person on the page | Register, sign in, reload, sign out. |
| Someone running the lab | Start local PostgreSQL, the backend on profile `local`, then the Vite page. |
| Someone reviewing the design | Dual-token auth, CSRF on cookie posts, hashed refresh tokens, generic login failures. |

## 2. Design principles

1. **Access token in memory.** Lifetime 10 minutes. Never `localStorage`.
2. **Refresh token in an HttpOnly cookie.** Path `/api/v1/auth`. Rotated on every refresh. Reuse revokes the family.
3. **CSRF on unsafe methods.** `csrf.spa()`. The SPA sends `X-XSRF-TOKEN`.
4. **Same site.** Vite proxy locally. Production SPA and API share one site.
5. **Generic login failure.** Unknown email, bad password, disabled, and locked all look the same.
6. **Argon2id passwords.** 12 to 128 characters at registration.
7. **Legal paths only.** Auth routes, `/me`, and the three health paths. Any other path is **404**.
8. **Tests do not call Cloud SQL.** `mvn clean test` from `backend/` is the gate after Gate 2. JaCoCo line coverage must be at least 0.80.
9. **React starts after Gate 4.** A green `mvn clean test` from `backend/` means the backend is implemented. Then build the client. Page style follows [Control Center](https://www.controlcenter.com/).

## 3. How one session works

1. The page loads and calls `GET /api/v1/auth/csrf`, then `POST /api/v1/auth/refresh`.
2. Register or sign in sends the CSRF header. Success stores the access token in memory and shows the signed-in card.
3. A later **401** triggers one refresh. Concurrent callers wait.
4. Sign out revokes the refresh token and returns to the form.

## 4. User manual

Gate 2 is approved. The backend is generated in Stage 3. When the app exists:

1. Start local PostgreSQL 18 and set `DB_URL`, `DB_USER`, `DB_PASSWORD`, and `JWT_SIGNING_KEY`.
2. From `backend/`, start `mvn spring-boot:run -Dspring-boot.run.profiles=local`.
3. From `frontend/`, run `npm run dev`.
4. Open the Vite URL. Register, confirm the signed-in card, reload, and sign out.

## 5. What this version does not do

- No password reset, email verification, OAuth, or MFA.
- No admin user list.
- No Swagger UI until brownfield playbook 01 is signed.
- No tokens in `localStorage` or `sessionStorage`.
- No CSRF disabled.
- No live Cloud SQL calls in `mvn clean test`.

Paths and fields: `specs/contracts/openapi.yaml`. Page behavior: `specs/frontend/PRD.md` and `specs/frontend/DESIGN.md`. Words: `specs/domain/glossary.md`.
