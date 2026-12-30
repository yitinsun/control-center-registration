# Testing plan: backend v1

Gate 4 command, from `backend/`:

```bash
mvn clean test
```

JaCoCo line coverage must be ≥ 0.80. No `@Disabled` and no `@Ignore`. Tests must not call Cloud SQL or Secret Manager.

## Mandatory classes

### `JwtServiceTest`

| Case | Expected |
| --- | --- |
| Issue then parse a token | Subject, email, and role match. Expiry is 10 minutes ahead. |
| Tampered signature | Rejected |
| Expired token | Rejected |
| Wrong audience | Rejected |

### `AuthServiceTest`

Uses the test database or fakes that enforce unique email, unique username, and refresh-token hash lookup.

| Case | Expected |
| --- | --- |
| Register a new user | User row exists. Password is not stored in plaintext. Refresh family created. Audit `REGISTER`. |
| Register duplicate email | Conflict. No second user. |
| Login success | `failed_attempts` is 0. Audit `LOGIN_SUCCESS`. |
| Login unknown email | Same failure as a bad password. Dummy hash still runs. |
| Five failed logins | `locked_until` is about 15 minutes ahead. Audit `ACCOUNT_LOCKED`. |
| Login while locked | Failure. Counter does not unlock the account. |
| Refresh with a live token | Old row revoked. Successor in the same family. Audit `TOKEN_REFRESH`. |
| Refresh with a revoked token | Whole family revoked. Audit `TOKEN_REUSE_DETECTED`. |
| Refresh past `family_expires_at` | Rejected. Family is not extended. |
| Logout | Presented token revoked. Audit `LOGOUT`. |

### `RefreshTokenRepositoryTest`

`findByTokenHashForUpdate` returns the row. A second concurrent refresh of the same hash sees `revoked = true` after the first transaction commits.

### `AuthLocalFlowTest`

`@SpringBootTest` with a random port. H2 in PostgreSQL mode. Flyway applies `classpath:db/migration-h2/V1__init_auth_schema.sql` as specified in `SYSTEM_DESIGN.md`. Test config sets `app.auth.cookie-secure` to `false` so the HTTP client can store `cc_refresh_token`. CSRF header is sent on unsafe methods.

| Case | Expected |
| --- | --- |
| `GET /api/v1/auth/csrf` | **204** and `XSRF-TOKEN` cookie |
| Register | **201**, `accessToken` present, `cc_refresh_token` HttpOnly cookie, no refresh token in JSON |
| Register duplicate | **409** problem body |
| Login | **200** |
| Login bad password | **401** generic problem. Body does not say whether the email exists. |
| `GET /api/v1/control-center/me` with Bearer | **200** user summary |
| `GET /api/v1/control-center/me` without Bearer | **401** |
| Refresh with cookie | **200** and a new refresh cookie |
| Replay the previous refresh cookie | **401**. Family reuse recorded. |
| Logout | **204**. Cookie cleared. Later refresh is **401**. |
| `POST /api/v1/auth/login` without `X-XSRF-TOKEN` | **403** |
| `GET /api/v1/unknown` | **404** |
| `GET /actuator/health/liveness` | **200**, and the body does not depend on a Cloud SQL call |
| `GET /actuator/health/readiness` | **200** while the test datasource is up |

No test in this class calls Google Cloud.

## Local UI against that profile

This is how a person runs the React client against the backend. It is not a second coverage gate.

1. Start local PostgreSQL 18 and set `DB_URL`, `DB_USER`, `DB_PASSWORD`, and `JWT_SIGNING_KEY`.
2. From `backend/`: `mvn spring-boot:run -Dspring-boot.run.profiles=local`
3. From `frontend/`: `npm run dev`
4. Open the Vite URL. Register, confirm the signed-in panel, reload the page, and confirm the session returns. Sign out.

The browser talks to `http://localhost:8080` through the Vite proxy. Nothing in this loop uses Cloud SQL.

## Not mandatory in v1

A live Google Cloud project, Docker, Testcontainers, Cloud SQL Auth Proxy, and a browser automation library. The opt-in frontend check is specified in `specs/frontend/TESTING_PLAN.md`.
