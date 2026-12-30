# 03 — Security boundary

Brownfield playbook. Run only after Gate 4 is green. This playbook adds no dependency and does not edit `backend/pom.xml` by itself.

Signed work, if a human still wants a security pass, is limited to confirming:

* CSRF remains `csrf.spa()`. It is not disabled.
* The access token is not stored in `localStorage` or `sessionStorage`.
* Refresh tokens are stored only as SHA-256 digests.
* Cookie `cc_refresh_token` is `HttpOnly`, `Secure`, `SameSite=Strict`, path `/api/v1/auth`.
* Login failures stay generic **401**, including locked accounts.
* Liveness does not call Cloud SQL.
* Logs and problem bodies do not print `JWT_SIGNING_KEY`, `DB_PASSWORD`, raw refresh tokens, or JWTs.
* `application.yml` still contains placeholders only.

If the requested change is a new filter beyond the signed chain, a new dependency, disabling CSRF, or putting tokens in browser storage, halt and re-plan.
