# BigBuckz Safari 403 / forbidden — first-party session deployment

## Reproduced from code (not yet deployed)
The existing standalone frontend https://bigbuckz-frontend.onrender.com always calls the separate API host https://bigbuckz.onrender.com. Spring Boot stores its authenticated identity in the `JSESSIONID` session cookie. JavaScript in `frontend/js/auth.js` holds only the user's UI metadata in sessionStorage. Safari Intelligent Tracking Prevention may refuse the API host's cookie when it is used as a third party, so login returns a JSON user response and the next secured API GET fails 403 for every role. CORS and SameSite=None/Secure do not guarantee third-party cookie access.

## Permanent solution without buying a domain
Package the static frontend into the backend Spring Boot JAR so the frontend, login and API are **all first-party on the same origin**, `https://bigbuckz.onrender.com`. The opt-in `Dockerfile.same-origin` builds both from repository root. `frontend/js/api.js` uses `window.location.origin` only when running on `bigbuckz.onrender.com`. The old standalone Render static site can remain for fallback but **must not be used for Safari acceptance testing** after this deployment.

## Deployment steps (Render Dashboard; do not change secrets in Git)
1. Merge this PR only after Backend CI and Frontend CI pass.
2. In the existing backend **Web Service** settings (current hostname `bigbuckz.onrender.com`), set Root Directory to blank (repository root), Dockerfile Path to `./Dockerfile.same-origin`, branch `main`, Docker runtime and keep the existing database and other environment variables. If Render disallows updating the root directory of an existing service, create a separate staging web service using this Dockerfile and confirm it works before changing production. Do not create/duplicate a database.
3. Deploy that service. Confirm `https://bigbuckz.onrender.com/index.html` loads the actual login HTML and `https://bigbuckz.onrender.com/css/base.css` loads CSS. Only then test login.
4. Open `https://bigbuckz.onrender.com/index.html` in Safari (not `https://bigbuckz-frontend.onrender.com`); login and open the Admin, Manager and Accountant dashboards. All `/api/` calls should now use `https://bigbuckz.onrender.com/api/...` (same host as page).
5. The session cookie must be `Secure` for HTTPS. For same-origin only, recommended environment is `SESSION_COOKIE_SECURE=true`, `SESSION_COOKIE_SAME_SITE=lax` (however the earlier cross-origin static frontend will **no longer work** reliably with lax). Leave `BIGBUCKZ_CORS_ORIGINS` configured until the separate frontend is retired if desired.
6. Verify login, GET `/api/accounts`, role-specific dashboard data, new journal source-document submission, CSRF-protected actions, View PDF, and logout in Safari and Chrome; inspect the live cookie and request URLs through Safari Web Inspector if still failing.
7. After verified, change documentation/navigation to the canonical single-origin URL and consider redirecting the old static site only after deployment.

## Verify the diagnosis without a production change
Safari settings may temporarily allow third-party tracking cookies if `Prevent Cross-Site Tracking` is off, but this is a **diagnostic workaround, not the required security fix**. Do not ask end users to turn tracking protection off permanently.

## Do not do
- Do not disable Spring Security, role checks, authentication, CSRF or session validation.
- Do not store session tokens in localStorage.
- Do not add wildcard CORS with credentials.
- Do not change the production Postgres journal data: the 28 solved-problem journals are fully reconciled.

The local development `localhost:5500` -> `localhost:8080` routing and the existing standalone frontend remain untouched until an intentional deployment switch.


## Render configuration-free deployment (selected for current production)
The current Render backend service is already configured with Root Directory `backend/`, Dockerfile `./Dockerfile`, Docker context `.`, and automatic deploy on commits to `main`. Changing these dashboard settings is not necessary.

The companion PR `phoenix/safari-same-origin-embedded-assets` embeds **all 91** files from `frontend/` into `backend/src/main/resources/static/` in the same Git commit, using identical Git blobs. Spring Boot's existing Docker build packages them into the existing executable JAR. The new `Embedded frontend parity` GitHub Actions check asserts the two directories are identical; any future frontend change **must be mirrored** into the backend static directory before merging or the CI check will fail.

To update both copies locally:
```powershell
Copy-Item frontend\* backend\src\main\resources\static\ -Recurse -Force
```
For deletions, perform a proper directory synchronization (remove stale assets from embedded copy) before commit. The parity CI enforces equality.

Once this PR merges and Render's **existing automatic backend deploy** succeeds, use `https://bigbuckz.onrender.com/index.html` on Safari. The earlier PR #85 API helper recognizes this hostname and routes requests to the same origin. No environment-secret, database or session-security changes were made. `SESSION_COOKIE_SECURE=true` on the existing HTTPS backend remains recommended; the Safari fix does not depend on changing any credentials.

The earlier Dockerfile.same-origin plan is still available for future deployments but is **not required** for the embedded-assets route. This route avoids a Render dashboard settings change.
