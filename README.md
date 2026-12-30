# control-center-registration

GCP Deployment: React, Spring Boot and PostgreSQL.

A person registers, signs in, and stays signed in through a rotating refresh cookie. A Spring Boot API is the backend. Cloud SQL for PostgreSQL is the system of record. A React client holds the access token in memory.

The HTTP contract is `specs/contracts/openapi.yaml`. Product rules are in `specs/greenfield/PRD.md`. The React client is specified in `specs/frontend/`. Agent halt rules are in `AGENTS.md`. The file map is `.assets/SDD-Structure.txt`. The page brochure is `.assets/Control-Center-Registration-Guidelines.md`.

## Stack

| Part | Choice |
| --- | --- |
| Backend | Java 21, Spring Boot 4.2.1, Spring Security 7.2.1, Maven, package `com.yitinsun.registration` |
| Database | Cloud SQL for PostgreSQL 18, Flyway |
| Secrets | Secret Manager values read as `JWT_SIGNING_KEY` and `DB_PASSWORD` |
| API docs | springdoc OpenAPI UI 3.3.0 |
| Frontend | Node.js 24, React 19.3, TypeScript 7.1, Vite 8.4, Axios 1.23.0 |

## HTTP API

| Method | Path | Result |
| --- | --- | --- |
| `GET` | `/api/v1/auth/csrf` | **204**. Writes `XSRF-TOKEN`. |
| `POST` | `/api/v1/auth/register` | **201** and refresh cookie, or **409**. |
| `POST` | `/api/v1/auth/login` | **200** and refresh cookie, or generic **401**. |
| `POST` | `/api/v1/auth/refresh` | **200** and rotated cookie, or **401**. |
| `POST` | `/api/v1/auth/logout` | **204**. |
| `GET` | `/api/v1/control-center/me` | **200** current user, or **401**. |
| `GET` | `/actuator/health` | Aggregate health. |
| `GET` | `/actuator/health/liveness` | Process only. |
| `GET` | `/actuator/health/readiness` | Process plus database. |
| `GET` | `/swagger-ui.html` | Swagger UI. |
| `GET` | `/v3/api-docs` | OpenAPI document. |

Any other path returns **404**. Client errors use `application/problem+json`. Unsafe methods require `X-XSRF-TOKEN`.

## Run locally

Profile `local` talks to local PostgreSQL. Copy `.env.example` to `.env` and set `DB_PASSWORD` and `JWT_SIGNING_KEY`. Do not commit `.env`.

From `backend/`:

```
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

From `frontend/`:

```
npm install
npm run dev
```

Open the Vite URL. The dev server proxies `/api` and `/actuator` to `http://localhost:8080`. Register or sign in on that page.

Local Swagger UI: `http://localhost:8080/swagger-ui.html`.

## Run on Google Cloud

The hosted service is one Cloud Run revision that serves the React build and the API on the same HTTPS origin:

`https://control-center-registration-zpo2oiv4mq-uc.a.run.app`

The process reads `DB_URL`, `DB_USER`, `DB_PASSWORD`, and `JWT_SIGNING_KEY`. Cloud Run injects the two secret values from Secret Manager. A Cloud SQL Auth Proxy sidecar listens on `127.0.0.1:5432` so the JDBC URL stays `jdbc:postgresql://127.0.0.1:5432/registration`. The container listens on `PORT`.

Do not put a production password, JWT, or signing key in the repository. The Cloud SQL instance is `registration-pg` in `us-central1`. `deploy/cloud-run-service.yaml` is the service shape. `Dockerfile` builds the same-site image.

Cloud SQL, Cloud Run, Artifact Registry, and Secret Manager can incur charges while they run.

## Tests

From `backend/`:

```
mvn clean test
```

JaCoCo line coverage must be at least 80%. Tests use H2. They must not call Cloud SQL or Secret Manager.

From `frontend/`:

```
npm test
```

`npm test` uses a fake adapter and does not need the backend. The opt-in integration file runs only when `AUTH_API_BASE` is set. Point that variable at the local backend, not at a Cloud Run host:

```
AUTH_API_BASE=http://localhost:8080 npm test
```

## Repository map

| Path | Role |
| --- | --- |
| `backend/` | Spring Boot module |
| `frontend/` | React client |
| `Dockerfile` | Same-site image: React build plus the API jar |
| `deploy/cloud-run-service.yaml` | Cloud Run service with the Cloud SQL Auth Proxy sidecar |
| `specs/greenfield/` | Backend product, design, stack, and tests |
| `specs/frontend/` | React product, design, stack, and tests |
| `specs/contracts/openapi.yaml` | HTTP contract |
| `specs/domain/glossary.md` | Shared auth language |
| `specs/brownfield/` | Signed changes after the first backend build |
| `AGENTS.md` | Gate and lifecycle rules for agents |
