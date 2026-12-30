# Agent governance (control-center-registration)

This repo is a gated SDLC. Specs in `specs/greenfield/` are binding. Do not invent APIs, dependencies, or coverage numbers.

File map: `.assets/SDD-Structure.txt`. Design note `.notes/app-design-01.md` is an input. Where it disagrees with a spec, the spec wins. Closed choices are in `specs/scenarios/03-ambiguous.md`.

Cursor skill loader: `.cursor/skills/control-center-registration-sdlc/SKILL.md` (opt-in). Scenario files under `specs/scenarios/` are evaluation indexes. They do not generate code.

## Before any work

1. Read `.assets/SDD-Structure.txt`, `specs/greenfield/INSTRUCTIONS.md`, and `specs/greenfield/ORCHESTRATION_MANIFEST.md`.
2. Use the other specs only for their role:
   - Product: `specs/greenfield/PRD.md`
   - Design: `specs/greenfield/SYSTEM_DESIGN.md`
   - Stack: `specs/greenfield/TECH_STACK.md`
   - Tests: `specs/greenfield/TESTING_PLAN.md`
   - Language: `specs/domain/glossary.md`
   - HTTP contract: `specs/contracts/openapi.yaml` (same paths and status codes as `PRD.md`)
   - React client: `specs/frontend/PRD.md`, `DESIGN.md`, `TECH_STACK.md`, `TESTING_PLAN.md`
3. Brownfield playbooks in `specs/brownfield/` apply only after Gate 4 is green. One playbook per change.

## Gate 2 lock (Stage 3)

Do not create or edit `backend/pom.xml`, `backend/src/**`, or other functional Java until the workspace root contains `GATE2_APPROVAL.txt` with a line `[APPROVED: HUMAN_ENGINEER_ID]`.

Allowed before approval: `specs/**`, `AGENTS.md`, `.cursor/rules/**`, `.cursor/skills/**`, `.assets/**`, `SDLC_AUDIT_LOG.json`, `SDLC_METRICS.json`, `README.md`.

If the approval file is missing or lacks that line, refuse to implement and tell the operator to write it (and optionally `git tag gate2-approved`). Do not invent the signature.

After Gate 2 is approved, repairing the implementation so it matches the current contract does not need a new human signature.

## After approval

- Stage 3, all three before tests:
  - **3A** Flyway `V1__init_auth_schema.sql` and `backend/src/main/resources/application.yml` (environment placeholders only)
  - **3B** `com.yitinsun.registration.application.AuthService` (rotation, reuse detection, lock)
  - **3C** Spring Boot module (`backend/pom.xml`, controllers, `SecurityConfig`, JWT filter, health)
- Stage 4–5: `TESTING_PLAN.md`. From `backend/`, `mvn clean test`, JaCoCo line coverage ≥ 80%, no `@Disabled` / `@Ignore`. Max **3** repair retries, then Safe-Stop. Tests must not call Cloud SQL or Secret Manager.
- Stage 6–7: actuator probes and the four named counters, then measured entries in `SDLC_METRICS.json` and the Outputs section of `specs/scenarios/01-greenfield.md`.
- Log every mutation in `SDLC_AUDIT_LOG.json` (`INSTRUCTIONS.md`). Never write a password, JWT, raw refresh token, `JWT_SIGNING_KEY` value, or `DB_PASSWORD` value into that log, `SDLC_METRICS.json`, or scenario Outputs. Name the property only.

## High impact — stop and ask

Schema changes after Gate 2, a new HTTP path, `backend/pom.xml` dependencies not listed in `TECH_STACK.md`, or lowering the 80% / mandatory test bar.

## Out of the backend v1

Password reset, email verification, OAuth, MFA, admin user management, Redis, Kafka, tokens in `localStorage`, CSRF disabled, and any HTTP path not named in `PRD.md`. Greenfield v1 excluded springdoc. Signed brownfield playbook 01 added `org.springdoc:springdoc-openapi-starter-webmvc-ui` 3.3.0.

## Frontend

Specs in `specs/frontend/` and `.cursor/rules/20-frontend-react.mdc` are binding when building the React client. Node.js is not a backend dependency. Do not generate `frontend/src/**` or `frontend/package.json` during the Java stages. Backend Gate 4 is `mvn clean test` from `backend/`. A green Gate 4 means the backend is implemented; then start the React client. Style follows `specs/frontend/DESIGN.md` and [Control Center](https://www.controlcenter.com/). The client calls only the operations in `specs/contracts/openapi.yaml`.
