# Scenario 02 — Brownfield

Evaluation index for changes after Gate 4. This file does not generate code.

Playbooks, in order:

1. `specs/brownfield/01-add-swagger.md`
2. `specs/brownfield/02-legal-paths.md`
3. `specs/brownfield/03-security-boundary.md`
4. `specs/brownfield/04-refine.md`

## Outputs

Record the playbook filename and the signature line after each one is approved and applied. Leave the list empty until then.

* Applied:
  * `specs/brownfield/01-add-swagger.md` — `[APPROVED: yitin] specs/brownfield/*.md`
  * `specs/brownfield/02-legal-paths.md` — `[APPROVED: yitin] specs/brownfield/*.md`
  * `specs/brownfield/03-security-boundary.md` — `[APPROVED: yitin] specs/brownfield/*.md`
  * `specs/brownfield/04-refine.md` — `[APPROVED: yitin] specs/brownfield/*.md`
* Gate command: `mvn clean test` from `backend/` — BUILD SUCCESS, Tests run: 18, Failures: 0, Errors: 0, Skipped: 0
* JaCoCo line ratio (`jacoco.csv`): 0.952853598014888 (384 lines covered, 19 lines missed)
* springdoc artifact: `org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.0`
