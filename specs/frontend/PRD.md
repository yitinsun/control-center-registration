# Frontend PRD: Control Center Registration client

The client registers, signs in, restores a session, and signs out. It does not own account state. The contract is `specs/contracts/openapi.yaml`.

Build this pass only after the backend Gate 4 is green. Gate 4 is `mvn clean test` from `backend/`. A green Gate 4 means the backend is implemented, and that is when React client implementation starts. Style follows `specs/frontend/DESIGN.md` and [Control Center](https://www.controlcenter.com/). Do not change the OpenAPI file from the client.

## 1. Startup

* Call `GET /api/v1/auth/csrf`.
* Then call `POST /api/v1/auth/refresh`.
* On **200**, keep the access token in memory and show the signed-in panel.
* On **401**, show the sign-in form.

## 2. Register and sign in

* Register fields: `fullName`, `username`, `email`, `password`.
* Sign-in fields: `email`, `password`.
* Client checks match the OpenAPI constraints. Register password minimum is 12 characters. Sign-in does not apply that minimum.
* Send `X-XSRF-TOKEN` on every unsafe method. Axios uses `withCredentials: true` and `withXSRFToken: true`.
* **201** or **200:** store the access token in memory, call `GET /api/v1/auth/csrf` again, show the signed-in panel.
* **400**, **401**, **409**, or **429:** show `detail` from the problem body. Sign-in **401** uses one generic line, including when the account is locked.
* Do not write tokens to `localStorage` or `sessionStorage`.

## 3. Signed-in session

* Show `fullName`, `email`, and `username` from the user summary.
* API calls send `Authorization: Bearer <accessToken>`.
* A **401** on a non-auth path triggers one `POST /api/v1/auth/refresh`. Concurrent callers wait on that single refresh.
* After refresh, call `GET /api/v1/auth/csrf` again.
* **Sign out** calls `POST /api/v1/auth/logout`, clears the in-memory token, refreshes CSRF, and shows the sign-in form.

## 4. Out of this client

No password-reset form, no OAuth button, no admin user list, and no second authenticated product page beyond the signed-in panel that reads `/api/v1/control-center/me`.
