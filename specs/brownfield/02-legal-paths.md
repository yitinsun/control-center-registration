# 02 — Legal HTTP paths

Brownfield playbook. Run only after Gate 4 is green, and only after `01-add-swagger.md` if that playbook was signed. This playbook adds no dependency.

The process may serve only:

| Method | Path | Role |
| --- | --- | --- |
| `GET` | `/api/v1/auth/csrf` | CSRF cookie, **204** |
| `POST` | `/api/v1/auth/register` | Create account, **201** or problem |
| `POST` | `/api/v1/auth/login` | Sign in, **200** or problem |
| `POST` | `/api/v1/auth/refresh` | Rotate refresh token |
| `POST` | `/api/v1/auth/logout` | Sign out, **204** |
| `GET` | `/api/v1/control-center/me` | Current user |
| `GET` | `/actuator/health` | Aggregate health |
| `GET` | `/actuator/health/liveness` | Process only |
| `GET` | `/actuator/health/readiness` | Process plus database |
| `GET` | `/v3/api-docs`, `/v3/api-docs/swagger-config`, `/swagger-ui.html`, `/swagger-ui/**` | Only when playbook 01 is signed |

Any other path returns **404**. Do not add password reset, OAuth callbacks, or admin user routes. Do not expose actuator env or heap dumps.

Greenfield `AuthLocalFlowTest` already requests `GET /api/v1/unknown` and expects **404**. `mvn clean test` stays the gate. After this playbook, keep that test and add a legal-path check if a dedicated filter is introduced.
