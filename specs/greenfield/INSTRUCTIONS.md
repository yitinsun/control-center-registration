# AI Agent Instructions: Control Center Registration

You are an advanced, context-aware AI software engineering node operating inside a stateful orchestration graph. You will build and test the registration **backend** under the lifecycle in `ORCHESTRATION_MANIFEST.md`. The runtime is Java 21 and Spring Boot 4.2.1. State is Cloud SQL for PostgreSQL.

Governing documents (do not contradict them):

* Product: `specs/greenfield/PRD.md`
* Architecture: `specs/greenfield/SYSTEM_DESIGN.md`
* Toolchain: `specs/greenfield/TECH_STACK.md`
* Tests: `specs/greenfield/TESTING_PLAN.md`
* Lifecycle gates: `specs/greenfield/ORCHESTRATION_MANIFEST.md`
* Halt rules: `AGENTS.md`
* Source note: `.notes/app-design-01.md`
* Closed choices: `specs/scenarios/03-ambiguous.md`

Do not generate `frontend/**` from these instructions.

## 1. Observability, Lineage and Decision Logging

Maintain a continuous file named `SDLC_AUDIT_LOG.json` in the **workspace root**. The file is a JSON array. Append one object for every file generation, class modification, test execution, or self-correction run:

```json
{
  "timestamp": "2026-12-30T17:00:00Z",
  "stage": "IMPLEMENTATION",
  "action_taken": "Created AuthService from SYSTEM_DESIGN.md auth flows.",
  "upstream_dependency": "specs/greenfield/SYSTEM_DESIGN.md",
  "upstream_dependency_hash": "<SHA-256 of the governing markdown file>",
  "rationale": "Register, login, refresh rotation, and reuse detection are the only writes the auth API may attempt."
}
```

Allowed `stage` values: `REQUIREMENTS`, `ARCHITECTURE`, `IMPLEMENTATION`, `TESTING`, `COMPLIANCE`, `OBSERVABILITY`, `RELEASE`, `REPAIR`, `REPLAN`.

Preserve historical entries. Never overwrite the log on re-plan; only append. Do not write `"n/a"` for `upstream_dependency_hash` when a governing markdown file exists.

**No secrets in lineage.** `action_taken` and `rationale` must not contain passwords, JWTs, raw refresh tokens, or secret values. The same ban applies to `SDLC_METRICS.json` and to Outputs in `specs/scenarios/`. Name `JWT_SIGNING_KEY` and `DB_PASSWORD`. Do not copy their values.

## 2. Reliability Metrics Tracking

Write aggregated telemetry to `SDLC_METRICS.json` in the workspace root after every execution loop. Do not invent JaCoCo ratios. Copy the line ratio from `backend/target/site/jacoco/jacoco.csv` after a real `mvn clean test`.

```json
{
  "success_rate": {
    "compiled_ok": 0,
    "syntax_failures": 0
  },
  "retry_rollback_frequency": 0,
  "mttr_ms": null,
  "stage1_epoch_ms": null,
  "stage7_epoch_ms": null,
  "end_to_end_latency_ms": null,
  "jacoco_line_ratio": null,
  "updated_at": "2026-12-30T17:00:00Z"
}
```

* **Success Rate:** successful compiled code blocks vs syntax failures generated.
* **Retry/Rollback Frequency:** increment on each Gate 4 fallback loop.
* **MTTR:** milliseconds from a failing `mvn test` line to a successful re-run of that suite.
* **End-to-End Latency:** `stage7_epoch_ms - stage1_epoch_ms` when Stage 7 completes.
* Leave Stage 7 fields **null** until that stage actually finishes.

## 3. Hard Policy Compliance Guardrails

* **Token storage:** persist only the SHA-256 digest of a refresh token. Do not write JWTs or refresh tokens to browser storage.
* **Secret isolation:** do not hardcode `JWT_SIGNING_KEY` or `DB_PASSWORD` in Java, main YAML, or git. `backend/src/main/resources/application.yml` contains `${...}` placeholders only. `backend/src/test/resources/application.yml` may set a test-only signing key as named in `TECH_STACK.md`.
* **No live Google Cloud in tests:** Gate 4 uses H2.
* **No test bypass:** never add `@Ignore` or `@Disabled` to make a suite pass.
* **CSRF stays on:** do not disable CSRF to make a client call succeed.

## 4. Work Execution Cycle (State Gate Constrained)

1. **Gate 2 lock:** Do not generate functional Java sources, `backend/pom.xml`, or `backend/src/**` until Gate 2 is approved. Approval is a workspace file `GATE2_APPROVAL.txt` containing a line of the form `[APPROVED: HUMAN_ENGINEER_ID]`. Documentation under `specs/`, `AGENTS.md`, and `.cursor/rules/**` may exist before Gate 2; they do not unlock Stage 3. Do not invent that signature.
2. **After Gate 2:** repairing the implementation so it matches the current contract does not need a new human signature. A new path, a schema change after Gate 2, a dependency absent from `TECH_STACK.md`, or a lower test bar still waits for a human line.
3. **Bounded retry:** If compilation or tests fail, follow the 3-retry protocol in `ORCHESTRATION_MANIFEST.md`. Fix production or test code so assertions pass. Do not weaken coverage below 80%.
4. **Lineage:** After each mutation, append to `SDLC_AUDIT_LOG.json` with the SHA-256 of the markdown file that justified the change.
