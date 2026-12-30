# Glossary

Words below are the ones the API, the auth service, and the React client share.

| Term | Meaning |
| --- | --- |
| User | One `users` row. Created at registration with role `ROLE_USER`. |
| Access token | Short-lived JWT. Lifetime 10 minutes. Held in React memory. Sent as `Authorization: Bearer`. |
| Refresh token | Opaque 256-bit value. Held only in cookie `cc_refresh_token`. Stored in PostgreSQL as a SHA-256 hex digest. |
| Refresh family | All refresh tokens that descend from one login or registration. Identified by `family_id`. Absolute expiry 7 days. |
| Rotation | Redeeming a refresh token revokes it and issues a successor in the same family. |
| Reuse detection | Presenting an already revoked refresh token revokes the whole family. |
| CSRF token | Value in cookie `XSRF-TOKEN`. The SPA copies it to header `X-XSRF-TOKEN` on unsafe methods. |
| Account lock | After 5 consecutive failed logins, `locked_until` is 15 minutes ahead. Login still returns the generic **401**. |
| Problem Detail | RFC 9457 body with `type`, `title`, `status`, and `detail`. |
| Bootstrap | SPA startup: `GET /api/v1/auth/csrf`, then `POST /api/v1/auth/refresh`. |

## Audit events

| Event | Meaning |
| --- | --- |
| `REGISTER` | Account created. |
| `LOGIN_SUCCESS` | Password accepted. |
| `LOGIN_FAILURE` | Login rejected. |
| `TOKEN_REFRESH` | Refresh token rotated. |
| `TOKEN_REUSE_DETECTED` | Revoked refresh token presented again. |
| `LOGOUT` | Refresh token revoked by logout. |
| `ACCOUNT_LOCKED` | Failed-login threshold reached. |
