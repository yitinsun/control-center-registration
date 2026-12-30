---
name: control-center-registration-sdlc
description: >-
  Runs the gated spec-first Spring Boot SDLC for this repo (PRD, design, stack,
  tests, Gate 2 HITL, JaCoCo, audit log). Use when implementing the Control
  Center Registration backend from specs/greenfield, or when the user mentions
  AGENTS.md, Gate 2, or the backend SDLC.
disable-model-invocation: true
---

# Control Center Registration backend SDLC

Cursor loads this file when the skill is attached. Product behavior lives in `specs/greenfield/`. Do not invent APIs, `pom` dependencies, or coverage.

## Instructions

1. Read `AGENTS.md`.
2. Read `specs/greenfield/INSTRUCTIONS.md` and `specs/greenfield/ORCHESTRATION_MANIFEST.md`.
3. Read `PRD.md`, `SYSTEM_DESIGN.md`, `TECH_STACK.md`, and `TESTING_PLAN.md` in `specs/greenfield/` for their roles only.
4. Keep `specs/contracts/openapi.yaml` aligned with `PRD.md`.
5. Honor Gate 2: no `backend/pom.xml` or `backend/src/**` until `GATE2_APPROVAL.txt` contains `[APPROVED: …]`. Do not invent that signature.
6. After approval, run 3A schema plus `application.yml`, 3B `AuthService`, and 3C the Boot module together, then `mvn clean test` from `backend/`. Repairing to match the current contract does not need a new human signature.
7. Brownfield playbooks in `specs/brownfield/` start only after Gate 4. `specs/scenarios/` records evaluation; it does not generate code.
8. Do not create `frontend/src/**` in this skill. After backend Gate 4 is green, the React client starts from `specs/frontend/`. Style follows `specs/frontend/DESIGN.md` and [Control Center](https://www.controlcenter.com/).
