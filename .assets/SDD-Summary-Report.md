# SDD summary — control-center-registration

Written 2026-12-30 from the specs and the build that followed them. The file map is `.assets/SDD-Structure.txt`.

This report does not generate code.

## Contents

1. [What Spec-Driven Development meant on this project](#1-what-spec-driven-development-meant-on-this-project)
2. [Every markdown file — key points](#2-every-markdown-file--key-points)
3. [Important considerations](#3-important-considerations)
4. [Naming conventions](#4-naming-conventions-here-and-how-other-projects-name-the-same-ideas)
5. [Common issues and what to do](#5-common-issues-and-what-to-do)
6. [Short reading order](#6-short-reading-order)

## 1. What Spec-Driven Development meant on this project

Spec-Driven Development (SDD) here means `.assets/SDD-Structure.txt` plus the markdown under `specs/` are the source of behavior. Code is a later reading of those files. An agent does not invent a path, a status code, a table, a Maven dependency, or a coverage number that the specs do not already name.

The experience of this repo split SDD into four kinds of document:

| Kind | Where | Role |
| --- | --- | --- |
| Generator specs | `specs/greenfield/` and `specs/frontend/` | These files are allowed to cause code, at their gates. |
| Change playbooks | `specs/brownfield/` | One signed playbook per change after Gate 4. |
| Evaluation indexes | `specs/scenarios/` | They record what should be true. They do not create tasks or code. |
| Agent controls | `AGENTS.md`, `INSTRUCTIONS.md`, `ORCHESTRATION_MANIFEST.md`, `.cursor/rules/*.mdc`, `.cursor/skills/control-center-registration-sdlc/SKILL.md` | These tell the agent when to stop. They are not the product. |

The design note `.notes/app-design-01.md` supplied the auth shape. Where it disagrees with the specs, the specs win. `specs/scenarios/03-ambiguous.md` is the v1 pick for the phrases that had more than one implementation.

### What worked

- Gate 2 is a file. `GATE2_APPROVAL.txt` contains `[APPROVED: yitin]`. Repairing the implementation so it matches the current contract does not need a new signature. A new path, a schema change after Gate 2, or a dependency absent from the signed stack still waits for a human line. Do not invent that signature.
- Product, design, stack, tests, the OpenAPI contract, and the closed choices were separate files. Paths and status codes exist in both `specs/greenfield/PRD.md` and `specs/contracts/openapi.yaml`, and they match.
- The build stayed the ordered pipeline: Gate 2, Stage 3 schema plus `AuthService` plus the Spring module, then `mvn clean test` from `backend/`, then the React client. Tests use H2. They do not call Cloud SQL or Secret Manager.
- The latest measured backend run is `mvn clean test` from `backend/`: 18 tests, 0 failures. `backend/target/site/jacoco/jacoco.csv` currently sums to 387 lines covered and 31 missed, ratio 0.925837320574163. `SDLC_METRICS.json` stores that ratio after this report. The client plan has no coverage percentage, so none was invented.
- Scenario 01 still records the first greenfield Gate 4: 16 tests and ratio 0.952141057934509. Scenario 02 records the brownfield exit: 18 tests and ratio 0.952853598014888. Later same-site repairs added lines. Specs win. Measured files win over a stale Outputs line.
- The React page speaks only the OpenAPI operations. It keeps the access token in memory, sends `X-XSRF-TOKEN`, and restores a session from the refresh cookie.

### Tendency

SDD in this form tends toward small, named artifacts and hard stops.

- One behavior, one file role. A design note that mentions password reset, OAuth, or tokens in `localStorage` stays context until `03-ambiguous.md` picks the other option.
- High-impact moves (a schema change after Gate 2, a `pom` dependency outside the signed stack, lowering the 80% bar) wait for a human signature.
- Ambiguity is a written pick: CSRF stays on, production is same-site, Argon2id, generic login **401**, H2 for Gate 4, PostgreSQL 18, Secret Manager, and Control Center page style.
- The agent is governed by files it must re-read (`AGENTS.md`, rules), not by chat memory.
- The risk that grows with SDD is drift. Scenario Outputs and some notes still carry older test counts. Specs win. Measured files win over a stale Outputs line.

### Technology the specs actually bound

**Backend.** Java 21, Spring Boot parent 4.2.1, Spring Security 7.2.1, Maven from `backend/`, artifact `registration`, groupId `com.yitinsun`, package `com.yitinsun.registration`. JaCoCo 0.8.16, line coverage at least 0.80. Greenfield allow-list: Web MVC, Security, OAuth2 resource server, JPA, Actuator, Validation, Flyway, PostgreSQL, BouncyCastle 1.87, Bucket4j 8.24.0, `starter-test`, H2 in test scope. Brownfield playbook 01 added `org.springdoc:springdoc-openapi-starter-webmvc-ui` 3.3.0 after a human signature. No JJWT, Redis, Kafka, Lombok, or CSRF disabled.

**Data.** Cloud SQL for PostgreSQL 18. Tables `users`, `refresh_tokens`, and `auth_audit_logs`. Refresh tokens are stored as SHA-256 hex. Production Flyway keeps `TIMESTAMPTZ`. Gate 4 uses `classpath:db/migration-h2`.

**Contract.** `specs/contracts/openapi.yaml` matches the PRD. CSRF is `GET /api/v1/auth/csrf` **204**. Register is **201** or **409**. Login is **200** or generic **401**. Refresh rotates the cookie. Logout is **204**. Current user is `GET /api/v1/control-center/me`. Health is the three actuator paths. Signed Swagger paths are `/v3/api-docs`, `/v3/api-docs/swagger-config`, `/swagger-ui.html`, and `/swagger-ui/**`. Any other path is **404**.

**Frontend.** Node is not a backend dependency. Node.js 24, React 19.3.1, TypeScript 7.1.2, Vite 8.4.6, Axios 1.23.0, Inter. The client calls relative URLs. Vite proxies `/api` and `/actuator` to `http://localhost:8080`. No router, no UI kit, and no coverage percentage.

**Hosted shape.** One Cloud Run service serves the React build and the API. A Cloud SQL Auth Proxy sidecar keeps JDBC on `127.0.0.1:5432`. Secrets stay in Secret Manager and are named `JWT_SIGNING_KEY` and `DB_PASSWORD`.

**Evidence files (not markdown).** `GATE2_APPROVAL.txt`, `SDLC_AUDIT_LOG.json`, `SDLC_METRICS.json`, `backend/target/site/jacoco/jacoco.csv`.

## 2. Every markdown file — key points

### Root

#### `README.md`

How to run the lab: profile `local` from `backend/`, then `npm run dev` from `frontend/`. Tests: `mvn clean test` and `npm test`. The hosted page is the Cloud Run URL. Do not put `JWT_SIGNING_KEY` or `DB_PASSWORD` values in the README.

**Consideration.** The previous README stopped at Stage 3. The current file names the running stack, Swagger, and the hosted origin.

#### `AGENTS.md`

The halt document the agent reads first. Lists which spec has which role. Gate 2 lock. Stage order. Tests from `backend/` with no live Cloud SQL, three retries, then stop. Secrets are named and not copied. Out of backend v1: password reset, email verification, OAuth, MFA, admin user management, Redis, Kafka, tokens in `localStorage`, CSRF disabled, and any HTTP path not named in `PRD.md`. Greenfield excluded springdoc. Signed playbook 01 added it. The React client starts after Gate 4 and does not change the OpenAPI contract.

**Consideration.** A new path is still a stop. This summary does not authorize one.

### `.assets/`

#### `SDD-Structure.txt`

The file map. Specs win when a design note disagrees. Package is `com.yitinsun.registration`.

**Consideration.** The brochure and the summary belong on this map. A brochure does not generate code.

#### `backend-frontend.txt`

The class and file map for `backend/` and `frontend/`. Package `com.yitinsun.registration`. Maven groupId `com.yitinsun`.

**Consideration.** Keep this map aligned with the trees. It is a map, not a second contract.

#### `Control-Center-Registration-Guidelines.md`

Brochure for the person on the page: why the registration page exists, the ten design principles, the session diagram, and the page manual. It does not add paths. Start steps are repeated in short form. Secret properties are named and their values are not copied.

**Consideration.** If a path, a cookie name, or a form label changes, edit the contract or the frontend PRD first, then this brochure. Do not let the brochure become a second contract.

#### `SDD-Summary-Report.md`

This file. It judges the tree. It does not generate code.

**Consideration.** Update it when a signed playbook changes the stack. Do not paste a new coverage ratio here until `mvn clean test` has produced it.

### `.notes/`

#### `app-design-01.md`

The long design note for dual-token auth, CSRF, same-site deploy, Cloud SQL, and Secret Manager.

**Consideration.** Where this note disagrees with a spec, the spec wins. Closed choices are in `specs/scenarios/03-ambiguous.md`.

### `specs/greenfield/`

These files generate the first backend.

#### `PRD.md`

Register, login, CSRF bootstrap, refresh, logout, and `GET /api/v1/control-center/me`. Problem bodies, health paths, and Secret Manager names are specified. Production serves the SPA and the API on one site.

**Consideration.** Password reset, OAuth, MFA, and admin user management stay out until a new signed playbook names them. The original PRD sentence that this repository does not create cloud resources describes the application. The operator later deployed the built service.

#### `SYSTEM_DESIGN.md`

Users, refresh families, CSRF, JWT, Argon2id, lock, and the filter chain. Liveness does not call Cloud SQL. Readiness does.

**Consideration.** Do not add a table or column after Gate 2 without a new signature.

#### `TECH_STACK.md`

The greenfield allow-list and the running YAML. Java 21, Boot 4.2.1, Security 7.2.1. Profile `local` uses local PostgreSQL defaults. Secret values stay in the environment.

**Consideration.** This file still lists springdoc as out of greenfield v1. That was true for the first build. Playbook 01 later added springdoc 3.3.0 with a signature.

#### `TESTING_PLAN.md`

`mvn clean test` from `backend/`. Zero failures, no `@Disabled` or `@Ignore`, JaCoCo line coverage at least 0.80. Mandatory classes: `JwtServiceTest`, `AuthServiceTest`, `RefreshTokenRepositoryTest`, `AuthLocalFlowTest`.

**Consideration.** Do not delete a row from this file to make a live Cloud SQL call easier.

#### `INSTRUCTIONS.md`

Read the manifest. Keep the PRD and `openapi.yaml` on the same paths and status codes. Do not invent a Gate 2 signature. Append `SDLC_AUDIT_LOG.json` when behavior changes. Update metrics only from a real JaCoCo CSV. Never store `JWT_SIGNING_KEY` or `DB_PASSWORD` values.

**Consideration.** Do not rewrite `SDLC_AUDIT_LOG.json` with a tool that reorders history. Append.

#### `ORCHESTRATION_MANIFEST.md`

Order: specs agree, Gate 2, Stage 3A/3B/3C together, then `mvn clean test` is green, then observability. High-impact stops match `AGENTS.md`. Brownfield playbooks start only after Gate 4, one at a time.

**Consideration.** Stage 7 fields stay measured. Do not invent coverage.

### `specs/domain/`

#### `glossary.md`

User, access token, refresh token, refresh family, rotation, reuse detection, CSRF token, account lock, Problem Detail, and bootstrap. Audit events include `REGISTER`, `LOGIN_SUCCESS`, `LOGIN_FAILURE`, `TOKEN_REFRESH`, `TOKEN_REUSE_DETECTED`, `LOGOUT`, and `ACCOUNT_LOCKED`.

**Consideration.** A locked account still returns the generic **401**.

### `specs/contracts/`

#### `openapi.yaml`

The wire contract. Same paths and fields as the PRD. Problem bodies follow RFC 9457. Swagger UI is a brownfield playbook, not this contract.

**Consideration.** Adding a path or a status code is a re-plan. Matching the current contract is allowed without a new signature.

### `specs/brownfield/`

One playbook per change, after Gate 4. `GATE2_APPROVAL.txt` contains `[APPROVED: yitin] specs/brownfield/*.md`.

#### `01-add-swagger.md`

Adds springdoc 3.3.0. After enablement: `/swagger-ui.html` and `/v3/api-docs`. Hide actuator paths from the UI. Do not document password reset or OAuth.

**Consideration.** Adding this dependency was high impact and needed a signature.

#### `02-legal-paths.md`

The process may serve only the signed table. Any other path returns **404**. The table includes the swagger-config path.

**Consideration.** A missing swagger-config path produces Swagger UI "Failed to load remote configuration".

#### `03-security-boundary.md`

Confirm CSRF spa, in-memory access token, SHA-256 refresh hashes, cookie flags, generic login **401**, liveness without Cloud SQL, and placeholder secrets.

**Consideration.** Do not disable CSRF or put tokens in browser storage.

#### `04-refine.md`

Rename, extra tests, and log field order. No new API, no new table, no new dependency.

**Consideration.** HTTP paths, status codes, and `application.yml` placeholders stay as specified.

### `specs/scenarios/`

Evaluation indexes. They do not generate code.

#### `01-greenfield.md`

The from-scratch path. Outputs record the first Gate 4: 16 tests, 378 covered, 19 missed, ratio 0.952141057934509.

**Consideration.** That Outputs line is older than the current `jacoco.csv` sum of 387 covered and 31 missed. Do not paste a later ratio over scenario 01 unless a new measured run is recorded there from a real command.

#### `02-brownfield.md`

Records the four signed playbooks. Exit check: 18 tests and ratio 0.952853598014888.

**Consideration.** Later same-site repairs added lines. The current CSV is the 387 / 31 measurement. Do not treat the older Outputs line as the current gate result.

#### `03-ambiguous.md`

Written picks: CSRF stays on; Vite proxy locally and same-site in production; only `/me` under control-center; Argon2id; Bucket4j; H2 for Gate 4; PostgreSQL 18; generic login **401**; Nimbus JWT; Secret Manager; unknown path **404**; Control Center page style.

**Consideration.** Separate `*.run.app` hosts are cross-site because `run.app` is a public suffix.

### `specs/frontend/`

#### `specs/frontend/PRD.md`

Register, sign in, restore a session, and sign out. Show problem `detail`. Keep the access token in memory.

**Consideration.** The client must not add a route. A local error string is not a new JSON field.

#### `DESIGN.md`

Control Center style: champagne page, temper-mint header, hypermint button, Inter. One registration card.

**Consideration.** A second page breaks this file even if the posts still work.

#### `specs/frontend/TECH_STACK.md`

Node.js 24, React 19.3, TypeScript 7.1, Vite 8.4, Axios 1.23.0. Vite proxies `/api` and `/actuator` to `http://localhost:8080`.

**Consideration.** Do not add a UI kit, a router, or a CORS filter as a substitute for the same-site deploy.

#### `specs/frontend/TESTING_PLAN.md`

`npm test` from `frontend/`. Fake adapter. No coverage percentage. Integration tests skip unless `AUTH_API_BASE` is set. Do not point that variable at a Cloud Run host.

**Consideration.** Do not invent a frontend coverage gate to mirror JaCoCo.

### `.cursor/rules/`

Markdown with YAML frontmatter. The extension is `.mdc`.

#### `00-lifecycle.mdc`

`alwaysApply`. Short form of `AGENTS.md`: Gate 2, stage order, three retries, no invented coverage, no secrets in lineage. The client does not change the OpenAPI contract.

**Consideration.** This file is in force on every chat. A brochure cannot quietly add a path.

#### `10-backend-java.mdc`

Applies to `backend/**`. Restates Boot 4.2.1, package `com.yitinsun.registration`, dual-token auth, and the test gate. Greenfield excluded springdoc. Signed playbook 01 added it.

**Consideration.** A frontend edit does not load this contract.

#### `20-frontend-react.mdc`

Applies to frontend TypeScript. Only the OpenAPI operations. Vite proxy. In-memory token. CSRF header. Control Center style.

**Consideration.** The rule is a pointer. Versions and layout live in the frontend specs.

### Skill

#### `.cursor/skills/control-center-registration-sdlc/SKILL.md`

Opt-in checklist (`disable-model-invocation`). When attached, the agent re-reads `AGENTS.md`, the greenfield instructions, and the manifest, then obeys Gate 2. After Gate 4, the React client starts from `specs/frontend/`.

**Consideration.** The skill is not a second product spec. If it and `PRD.md` diverge, `PRD.md` wins and the skill should be corrected.

## 3. Important considerations

1. Separate files that generate code from files that only judge it.
2. Put the human gate in a file the agent can read, with the line `[APPROVED: …]`, before a contract change or an unlisted dependency. The current Gate 2 line is `[APPROVED: yitin]`. Do not invent another.
3. One public contract. The page does not invent a path, and a brochure does not add one.
4. Name dependencies. An unlisted library is a stop, except a signed brownfield playbook.
5. Record ambiguous phrases as a pick. Do not emit password reset, OAuth, or tokens in `localStorage` "for later."
6. Copy measurements. Do not estimate coverage. The current `jacoco.csv` sum is 387 covered and 31 missed, ratio 0.925837320574163. Scenario 01 and scenario 02 still quote earlier runs.
7. Keep secrets in the property placeholder. Lineage names `JWT_SIGNING_KEY` and `DB_PASSWORD`. It does not copy the values.
8. Keep agent instructions shorter than the product spec, and point at it.
9. When `PRD.md` or `SYSTEM_DESIGN.md` changes mid-run, go back to the first stage in the manifest.
10. Production is same-site. Separate `*.run.app` hosts would drop `SameSite=Strict` cookies.
11. Module scripts, crossorigin stylesheets, and fonts send an `Origin` header. A same-site Cloud Run host must accept that origin.
12. Run Maven from `backend/`. There is no root aggregator `pom.xml`.
13. Profile `local` is the laptop loop. The default profile needs `DB_URL`, `DB_USER`, `DB_PASSWORD`, and `JWT_SIGNING_KEY`.
14. Tests must not call Cloud SQL or Secret Manager. Do not point `AUTH_API_BASE` at a Cloud Run host.

## 4. Naming conventions here, and how other projects name the same ideas

This repo uses role names in `ALL_CAPS` for the first build. Brownfield files are numbered kebab-case names because they are a sequence of signed changes.

| File | What it holds |
| --- | --- |
| `PRD.md` | What register, login, refresh, logout, current user, errors, and health do |
| `SYSTEM_DESIGN.md` | Tables, token families, CSRF, JWT, lock, filter chain |
| `TECH_STACK.md` | Versions and the dependency allow-list |
| `TESTING_PLAN.md` | Cases and the command |
| `INSTRUCTIONS.md` | How the agent logs and what it must not do |
| `ORCHESTRATION_MANIFEST.md` | Order and high-impact stops |
| `DESIGN.md` | Visual spec for the one page |
| `glossary.md` | Shared language |
| `openapi.yaml` | Paths, JSON fields, and status codes |
| `01-add-swagger.md` | Signed springdoc playbook |
| `02-legal-paths.md` | Signed path allow-list |
| `03-security-boundary.md` | Signed security confirmation |
| `04-refine.md` | Package and test refine |
| `01-greenfield.md` | The scenario, not a task list |
| `03-ambiguous.md` | Options, the v1 pick, and the halt |
| `00-lifecycle.mdc` | The agent rule that loads on every chat |
| `AGENTS.md` | Entry point at the repo root |
| `SKILL.md` | Entry point inside one skill folder |
| `SDD-Structure.txt` | The control tree. It wins until a human edits it |

Variations used by other documentation practices. These are naming habits, not a requirement to rename this repo.

### GitHub Spec Kit

`specs/<feature>/spec.md`, `plan.md`, `tasks.md`, sometimes `constitution.md`. This repo splits that trio into `PRD`, `SYSTEM_DESIGN`, `TECH_STACK`, and the manifest. It does not keep a `tasks.md`. A playbook is the closest thing to a task, and it still needs a signature before a contract change.

### AWS Kiro-style specs

`.kiro/specs/<feature>/requirements.md`, `design.md`, `tasks.md`. `requirements.md` corresponds to `PRD.md`. `design.md` folds together what this repo keeps apart as `SYSTEM_DESIGN.md` and `TECH_STACK.md`.

### BMAD and similar agile agent kits

`prd.md`, `architecture.md`, and one file per user story. Names are lowercase. This repo uses numbered brownfield playbooks instead of a story file.

### arc42

Numbered sections in one book, from goals through glossary. This repo numbers the greenfield scenario. Quality goals live in the PRD and the manifest.

### Architecture Decision Records

`docs/adr/0001-short-title.md`. Each file is one decision. This repo's `03-ambiguous.md` is the decision log. `GATE2_APPROVAL.txt` is a signature, not an ADR.

### Diátaxis

Tutorials, how-to, reference, explanation. `README.md` is the how-to for the two processes. `Control-Center-Registration-Guidelines.md` is the how-to for the page. `TECH_STACK.md` and `openapi.yaml` are reference. `SYSTEM_DESIGN.md` is explanation plus reference. There is no tutorial folder.

### C4

Context, container, component, code. The container picture is `SYSTEM_DESIGN.md` plus the local ports: the Vite page, the service on 8080, and PostgreSQL. A hosted revision adds Cloud Run and a Cloud SQL Auth Proxy sidecar.

### Contract-first HTTP

The path list is the spec and a long design note is optional. This repo is dual: `PRD.md` and `openapi.yaml` must match. Refresh families, reuse detection, and lock timing do not fit a JSON schema cleanly, which is why `SYSTEM_DESIGN.md` exists.

### Agent entrypoints

`AGENTS.md` at the root and `SKILL.md` in `.cursor/skills/control-center-registration-sdlc/`. Cursor rules use `.mdc` and YAML frontmatter (`description`, `globs`, `alwaysApply`). `.md` is for humans and generators. `.mdc` is for the editor to load on a glob.

### What to keep stable in this repo

Do not rename `PRD.md` or `openapi.yaml` without a re-plan. The gates cite these paths. A new product playbook should be the next number and a kebab-case verb phrase, and it needs a human signature before a contract change. A new decision that is not a task belongs in `specs/scenarios/`, not in a new `tasks.md`.

## 5. Common issues and what to do

| Issue | What to do |
| --- | --- |
| The agent starts changing paths or tables before anyone has approved the design. | Refuse until `GATE2_APPROVAL.txt` has a line `[APPROVED: …]`. The current line is `[APPROVED: yitin]`. Matching the current contract is allowed. Do not invent a new signature. |
| A new library is small and not on the allow-list. | Stop. Do not add the dependency first. springdoc was added only after playbook 01 was signed. |
| Someone asks for password reset, OAuth, MFA, Redis, Kafka, or tokens in `localStorage`. | Record the refusal. Those stay out of v1. |
| Scenario Outputs quote a coverage ratio that JaCoCo did not produce. | Copy the line counts from `backend/target/site/jacoco/jacoco.csv` after `mvn clean test`. The current CSV sum is 387 covered and 31 missed. If the csv is missing, run the tests. Do not invent the ratio. |
| The audit log contains a password, JWT, refresh token, or secret value. | Redact the value. Name `JWT_SIGNING_KEY` and `DB_PASSWORD` only. Append a note that does not repeat the value. |
| Rewriting `SDLC_AUDIT_LOG.json` reorders keys. | Append with a precise edit before the closing bracket. |
| `mvn clean test` fails. | Fix the code. Do not add `@Disabled` or `@Ignore`. Stop after three failed repairs. Do not lower the 0.80 bar. |
| `mvn spring-boot:run` cannot find the project. | Run it from `backend/`. There is no root aggregator pom. |
| The default profile starts and then fails on missing settings. | Set `DB_URL`, `DB_USER`, `DB_PASSWORD`, and `JWT_SIGNING_KEY`. Do not print the secret values. |
| Vite shows `ECONNREFUSED`. | The backend is not listening on 8080. Start it, then reload the page. |
| Swagger UI says it failed to load remote configuration. | Allow `GET /v3/api-docs/swagger-config`. A 404 on that path produces that message. |
| The hosted page is blank. | Module scripts and fonts send `Origin`. The same Cloud Run host must accept that origin. Hard-refresh after a new revision. |
| Port 8080 is already in use. | A previous backend is still listening. Stop that process before starting another. |
| The page cannot call the API in local Vite. | Keep the Vite proxy for `/api` and `/actuator`. Do not add a CORS filter as a substitute. |
| Two specs disagree on a path or a JSON field. | Re-plan if `PRD.md` or `SYSTEM_DESIGN.md` changed. Otherwise treat `openapi.yaml` and the PRD as the contract and fix the drift before more code. |
| Greenfield `TECH_STACK.md` says springdoc is out of v1, and the running app serves Swagger UI. | Greenfield v1 excluded it. Signed playbook 01 added it. Follow the signed playbook for the current tree. |

## 6. Short reading order

| If you want | Read |
| --- | --- |
| A first look | `AGENTS.md`, then `README.md`, then this file |
| How to use the page | `.assets/Control-Center-Registration-Guidelines.md` |
| How the page is laid out | `specs/frontend/PRD.md` and `specs/frontend/DESIGN.md` |
| Why the API is shaped this way | `specs/greenfield/PRD.md` and `specs/contracts/openapi.yaml` |
| Why auth is shaped this way | `specs/greenfield/SYSTEM_DESIGN.md` |
| What may be installed | `specs/greenfield/TECH_STACK.md`, `specs/brownfield/01-add-swagger.md`, and `specs/frontend/TECH_STACK.md` |
| What "done" means | The two `TESTING_PLAN.md` files and `ORCHESTRATION_MANIFEST.md` |
| What was refused | `specs/scenarios/03-ambiguous.md` |
| What the signed later changes were | `specs/brownfield/` and `specs/scenarios/02-brownfield.md` |
| What the agent must log | `specs/greenfield/INSTRUCTIONS.md` |
