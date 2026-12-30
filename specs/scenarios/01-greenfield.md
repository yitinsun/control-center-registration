# Scenario 01 — Greenfield

Evaluation index for the first build of the registration service. This file does not generate code.

## Intent

A gated backend exists for register, login, CSRF bootstrap, refresh, logout, and `GET /api/v1/control-center/me`, with PostgreSQL, hashed refresh tokens, and CSRF as specified. The React client is a separate pass.

## Preconditions

* `specs/greenfield/` and `specs/contracts/openapi.yaml` match.
* `GATE2_APPROVAL.txt` contains `[APPROVED: …]` before any `backend/src/**` edit.

## Outputs

Fill this section only from files and command output that exist. Leave a line blank until then.

* Gate 4 command: `mvn clean test` from `backend/` — BUILD SUCCESS, Tests run: 16, Failures: 0, Errors: 0, Skipped: 0
* JaCoCo line ratio (`jacoco.csv`): 0.952141057934509 (378 lines covered, 19 lines missed)
* Mandatory test classes present: `JwtServiceTest`, `AuthServiceTest`, `RefreshTokenRepositoryTest`, `AuthLocalFlowTest`
* `application.yml` contains secret values: no. Placeholders only.

Do not write a password, JWT, refresh token, or secret value here.
