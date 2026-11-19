# BigBuckz Frontend

Static HTML/CSS/JavaScript frontend for BigBuckz.

## Hosted Site

https://bigbuckz-frontend.onrender.com/index.html

The hosted frontend communicates with:

```text
https://bigbuckz.onrender.com
```

The frontend uses `credentials: "include"` for API requests so the Spring Boot session cookie is sent with authenticated requests.

## Local Run

From the repository:

```powershell
cd frontend
python -m http.server 5500
```

Then open:

```text
http://localhost:5500
```

When the site is opened from `localhost` or `127.0.0.1`, `js/api.js` automatically uses:

```text
http://localhost:8080
```

When the site is opened from the hosted Render domain, it uses:

```text
https://bigbuckz.onrender.com
```

## Render Static Site

- Service type: Static Site
- Branch: `main`
- Root directory: `frontend`
- Build command: none
- Publish directory: `.`
- URL: `https://bigbuckz-frontend.onrender.com`

No Supabase, database, Gmail, or service-role secrets should ever be placed in the frontend or configured as frontend environment variables.

## Hosted Authentication

The backend must allow the frontend origin through `BIGBUCKZ_CORS_ORIGINS` and use:

```text
SESSION_COOKIE_SAME_SITE=none
SESSION_COOKIE_SECURE=true
```

Without those settings, login can appear successful in the UI while later administrator API calls return `403 Forbidden` because the backend session cookie is not sent.

## Hosted Email

Hosted email delivery uses the backend's Resend HTTPS integration. Local development can also use Resend, or the SMTP fallback when Resend is not configured.

The frontend must never contain email-provider secrets or Supabase service-role credentials.

## Sprint 2 account integration

`js/api.js` exports `request(path, options)` with credentials included. For unsafe
`/api/accounts` requests, it obtains fresh GET `/api/auth/csrf` data with the same session,
sends the returned header/token, preserves the request body, and does not cache tokens
or automatically retry mutations. Use this helper for account forms. Direct clients
must implement the same session-bound CSRF flow. Ordinary account reads need no token.

The account screens, clickable rows, and ledger destination are not present in this
checkout. Jay owns those UI/routing features; Phoenix supports navigation data/final
integration and Jaymin supports backend behavior. Use returned `accountId` for selection
and GET `/api/accounts/{id}` for details; coordinate the actual destination route rather
than assuming a ledger transactions API exists. Audit history is not a ledger view.

UI requirements include independent Order entry (01/02 presentation), two-decimal money
with comma formatting, and official group UI controls. Preserve numeric API fields;
commas are presentation formatting. The team manually adds accounts; automatic provisioning
and journal posting are excluded. A journalizing navigation placeholder is UI work.

- [API/CSRF contract](../docs/sprint-2-account-api.md)
- [Backend integration notes](../backend/README.md)

From the repository root with Node 24:

```sh
node --test tests/frontend/account-csrf.test.mjs
```

Latest recorded helper result: **21 passed** using mocked fetch. Actual browser cookies,
origins, account UI, and ledger routing still require team acceptance evidence.
