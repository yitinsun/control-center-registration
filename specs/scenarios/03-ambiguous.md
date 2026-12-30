# Ambiguous requirements — decisions

Intent: a few phrases in the source note have more than one implementation. This file records the options, the v1 pick, and the risk. It does not assign implementation tasks. A new public API or a schema change stays halted until a human signature.

Lifecycle: `REQUIREMENTS` / `REPLAN` → append `SDLC_AUDIT_LOG.json`.

---

## CSRF versus SameSite only

**Vague phrase:** cookie-backed refresh can rely on `SameSite=Strict`.

| Option | Risk |
| --- | --- |
| A. Disable CSRF and trust SameSite | Same-site requests can still forge cookie posts |
| B. Keep `csrf.spa()` and send `X-XSRF-TOKEN` | SPA must bootstrap the CSRF cookie |

**v1 pick: B.**

---

## Cross-origin SPA

**Vague phrase:** React on port 5173 calls Spring Boot on port 8080.

| Option | Risk |
| --- | --- |
| A. Browser calls `:8080` with CORS | SPA cannot read `XSRF-TOKEN`; refresh cookie is cross-site on some hosts |
| B. Vite proxy locally; production on one site | Deploy must keep SPA and API on one site |

**v1 pick: B.** Separate `*.run.app` hosts are cross-site because `run.app` is a public suffix.

---

## Authenticated surface

**Vague phrase:** `/api/v1/control-center/**` is authenticated.

**v1 pick:** the only control-center route in v1 is `GET /api/v1/control-center/me`. Other control-center paths stay out until a signed playbook names them.

---

## Password hashing

**Vague phrase:** BCrypt cost 12.

**v1 pick:** Argon2id with OWASP parameters. BCrypt is not the encoder. Passwords may be 12..128 characters.

---

## Rate limiting

**Vague phrase:** Bucket4j or Cloud Armor.

**v1 pick:** Bucket4j in process on login and register. Cloud Armor may sit in front at deploy time and is not a `pom` dependency.

---

## Test database

**Vague phrase:** tests need PostgreSQL behavior.

**v1 pick:** Gate 4 uses H2 in PostgreSQL mode. Tests do not start Docker, Testcontainers, or Cloud SQL. Profile `local` uses a real local PostgreSQL 18.

---

## Cloud SQL version

**Vague phrase:** PostgreSQL 16+ or 19.

**v1 pick:** Cloud SQL for PostgreSQL 18, the Cloud SQL default. PostgreSQL 19 is Preview on Cloud SQL and is out of v1.

---

## Login lock disclosure

**Vague phrase:** map **423 Locked** for a locked account.

**v1 pick:** locked, unknown, disabled, and bad-password logins all return the same **401** Problem Detail.

---

## JWT library

**Vague phrase:** sign the access token with HMAC-SHA-256.

**v1 pick:** Nimbus from `spring-boot-starter-security-oauth2-resource-server`. JJWT is out of v1.

---

## Secrets

**Vague phrase:** Vault or AWS Secrets Manager.

**v1 pick:** Google Secret Manager. The process reads `JWT_SIGNING_KEY` and `DB_PASSWORD` from the environment. Those values are not committed.

---

## Unknown paths

**Vague phrase:** Spring Security `denyAll` on unmatched routes.

**v1 pick:** an unknown path returns **404** Problem Detail. Greenfield `AuthLocalFlowTest` already requires that. `denyAll` that answers **401** is not the v1 behavior.

---

## Email identity

**Vague phrase:** unique email.

**v1 pick:** trim and lowercase email before insert and login lookup. Username stays case-sensitive as submitted.

---

## Rate limit numbers

**Vague phrase:** rate-limit login and register.

**v1 pick:** 10 requests per minute per client IP on each of those two routes. Excess is **429**.

---

## H2 and TIMESTAMPTZ

**Vague phrase:** run the PostgreSQL migration on H2.

**v1 pick:** keep `TIMESTAMPTZ` in the production Flyway file. Gate 4 uses `classpath:db/migration-h2` with `TIMESTAMP WITH TIME ZONE` and the same tables.

---

## Test cookies on HTTP

**Vague phrase:** refresh cookie is `Secure`.

**v1 pick:** production and local HTTPS keep `Secure`. Gate 4 sets `app.auth.cookie-secure` to `false` because the test client talks HTTP to a random port.

---

## Problem type

**Vague phrase:** RFC 9457 `type`.

**v1 pick:** `about:blank`.

---

## Client IP

**Vague phrase:** record IP on audit and rate-limit rows.

**v1 pick:** `HttpServletRequest.getRemoteAddr()`. Do not trust `X-Forwarded-For` in v1.

---

## Page style

**Vague phrase:** a quiet paper page with brass accents.

**v1 pick:** follow the live Control Center look at [https://www.controlcenter.com/](https://www.controlcenter.com/): champagne page, temper-mint header, hypermint primary button, Inter type. Keep one registration card. Do not copy Evernorth logos or homepage photography.

---

## Orchestration runtime

**v1 pick:** Cursor agent + `specs/greenfield/ORCHESTRATION_MANIFEST.md` + `GATE2_APPROVAL.txt` + append-only `SDLC_AUDIT_LOG.json` / `SDLC_METRICS.json`. The Spring process does not call an LLM.
