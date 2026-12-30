# control-center-registration

GCP Deployment: React, Spring Boot and PostgreSQL.

A person registers, signs in, and stays signed in through a rotating refresh cookie. A Spring Boot API is the backend. Cloud SQL for PostgreSQL is the system of record. A React client holds the access token in memory.

The HTTP contract is `specs/contracts/openapi.yaml`. Product rules are in `specs/greenfield/PRD.md`. The React client is specified in `specs/frontend/`. Agent halt rules are in `AGENTS.md`. The file map is `.assets/SDD-Structure.txt`.

Gate 2 is approved. Stage 3 may create `backend/pom.xml` and `backend/src/**`. Backend Gate 4 is `mvn clean test` from `backend/`. A green Gate 4 means the backend is implemented; then start the React client. Page style follows [Control Center](https://www.controlcenter.com/).

## Stack

| Part | Choice |
| --- | --- |
| Backend | Java 21, Spring Boot 4.2.1, Spring Security 7.2.1, Maven, package `com.yitinsun.registration` |
| Database | Cloud SQL for PostgreSQL 18, Flyway |
| Secrets | Secret Manager values read as `JWT_SIGNING_KEY` and `DB_PASSWORD` |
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

Any other path returns **404**. Client errors use `application/problem+json`. Unsafe methods require `X-XSRF-TOKEN`.

## Implementation order

Stage 3 generates the backend. Gate 4 is `mvn clean test` from `backend/`. When that command is green, the backend is implemented and React client implementation starts. Local UI uses the Vite proxy so the browser stays on `http://localhost:5173`.
