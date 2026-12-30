# Frontend tech stack

Module root: `frontend/`.

| Item | Choice |
| --- | --- |
| Node.js | 24 |
| React | 19.3 |
| TypeScript | 7.1 |
| Vite | 8.4 |
| HTTP | Axios 1.23.0 |
| Tests | Vitest and Testing Library |

## Allowed dependencies

`react`, `react-dom`, `axios`, `@fontsource/inter`.

Dev: `typescript`, `vite`, `@vitejs/plugin-react`, `vitest`, `jsdom`, `@testing-library/react`, `@testing-library/jest-dom`, `@testing-library/user-event`, and the `@types/react` packages that match React 19.

No UI kit, no router library, no data-grid, no chart library, no analytics SDK.

Axios `withXSRFToken` must be the boolean `true`. Use Axios 1.23.0 or later so a truthy non-boolean value cannot leak the CSRF header.

## Dev proxy

`vite.config.ts` proxies `/api` and `/actuator` to `http://localhost:8080`. The client calls relative URLs. `VITE_API_URL` defaults to `/api/v1`. Do not point the browser at `http://localhost:8080` directly: the SPA would not be able to read the `XSRF-TOKEN` cookie.
