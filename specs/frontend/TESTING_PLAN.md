# Frontend testing plan

Command, from `frontend/`:

```bash
npm test
```

There is no coverage percentage for the client. Do not invent one.

## `App.test.tsx`

| Case | Expected |
| --- | --- |
| Startup with no refresh cookie | CSRF bootstrap runs. Sign-in form is visible. |
| Register a valid form | One `POST /api/v1/auth/register`. **201** shows the signed-in card. Access token is not written to `localStorage`. |
| Sign in | One `POST /api/v1/auth/login`. **200** shows the signed-in card. |
| Sign-in **401** | Generic failure line is visible. The signed-in card stays hidden. |
| Register **409** | Problem `detail` is visible. |
| Sign out | `POST /api/v1/auth/logout`. Sign-in form returns. |
| Reload path | Startup refresh **200** shows the signed-in card without typing a password. |

Use a fake Axios adapter or mocked `apiClient`. Do not call the backend or Cloud SQL. `npm test` must pass with no server running.

## Opt-in integration with the local backend

`src/App.integration.test.tsx` calls the real API. The whole file is skipped unless `AUTH_API_BASE` is set, so a normal `npm test` does not need Java.

Start local PostgreSQL and the backend first, from `backend/`:

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

Then, from `frontend/`:

```bash
AUTH_API_BASE=http://localhost:8080 npm test
```

| Case | Expected |
| --- | --- |
| Register a unique email | Signed-in card shows the full name |
| Sign out, then sign in | Signed-in card returns |
| Reload simulation: clear memory and call refresh | Signed-in card returns while the cookie is valid |

Use HTTP against `AUTH_API_BASE`. Do not mock that call. Do not point `AUTH_API_BASE` at a Cloud Run host.
