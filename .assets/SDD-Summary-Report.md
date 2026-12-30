# SDD summary — control-center-registration

Written 2026-12-30 from the specs. The file map is `.assets/SDD-Structure.txt`.

This report does not generate code.

## 1. What Spec-Driven Development means on this project

Spec-Driven Development (SDD) here means `.assets/SDD-Structure.txt` plus the markdown under `specs/` are the source of behavior. Code is a later reading of those files. An agent does not invent a path, a status code, a table, a Maven dependency, or a coverage number that the specs do not already name.

| Kind | Where | Role |
| --- | --- | --- |
| Generator specs | `specs/greenfield/` and `specs/frontend/` | These files are allowed to cause code, at their gates. |
| Change playbooks | `specs/brownfield/` | One signed playbook per change after Gate 4. |
| Evaluation indexes | `specs/scenarios/` | They record what should be true. They do not create tasks or code. |
| Agent controls | `AGENTS.md`, `INSTRUCTIONS.md`, `ORCHESTRATION_MANIFEST.md`, `.cursor/rules/*.mdc`, `.cursor/skills/control-center-registration-sdlc/SKILL.md` | These tell the agent when to stop. They are not the product. |

The design note `.notes/app-design-01.md` supplied the auth shape. Where it disagrees with the specs, the specs win. `specs/scenarios/03-ambiguous.md` is the v1 pick for phrases that had more than one implementation.

## 2. Current tree

Gate 2 is approved. `GATE2_APPROVAL.txt` contains `[APPROVED: yitin]`. The current spec tree is the documented pre-Stage-3 snapshot. `backend/` and `frontend/` source trees are not generated yet. `SDLC_METRICS.json` leaves `jacoco_line_ratio` null. Scenario 01 Outputs stay blank until a real `mvn clean test` exists.

Do not invent coverage. After Gate 2, repairing the implementation to match the current contract does not need a new signature.

## 3. Binding contract

| Method | Path | Result |
| --- | --- | --- |
| `GET` | `/api/v1/auth/csrf` | **204** |
| `POST` | `/api/v1/auth/register` | **201** or **409** / **400** / **429** |
| `POST` | `/api/v1/auth/login` | **200** or generic **401** / **429** |
| `POST` | `/api/v1/auth/refresh` | **200** or **401** |
| `POST` | `/api/v1/auth/logout` | **204** |
| `GET` | `/api/v1/control-center/me` | **200** or **401** |

CSRF header `X-XSRF-TOKEN` is required on unsafe methods. Refresh cookie `cc_refresh_token` is HttpOnly.

## 4. Gate 2 and later signatures

Gate 2 approval is on file. Stage 3 may create `backend/pom.xml` and `backend/src/**`. Repairing the implementation so it matches the current contract does not need a new human signature. A new path, a schema change after Gate 2, a dependency absent from `TECH_STACK.md`, or a lower test bar still waits for a human line.

## 5. Short reading order

| If you want | Read |
| --- | --- |
| A first look | `AGENTS.md`, then `README.md`, then this file |
| How to use the page | `.assets/Control-Center-Registration-Guidelines.md` |
| Why the API is shaped this way | `specs/greenfield/PRD.md` and `specs/contracts/openapi.yaml` |
| Why auth is shaped this way | `specs/greenfield/SYSTEM_DESIGN.md` |
| When the React client starts | After backend Gate 4 is green; style from `specs/frontend/DESIGN.md` and [Control Center](https://www.controlcenter.com/) |
| What may be installed | `specs/greenfield/TECH_STACK.md` and `specs/frontend/TECH_STACK.md` |
| What "done" means | The two `TESTING_PLAN.md` files and `ORCHESTRATION_MANIFEST.md` |
| What was refused | `specs/scenarios/03-ambiguous.md` |
| What the agent must log | `specs/greenfield/INSTRUCTIONS.md` |
