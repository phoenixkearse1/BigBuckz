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

## Hosted Email Note

Email delivery currently works in the local setup. The hosted Render free backend can block the Gmail SMTP connection, so use the local environment for the Sprint 1 email demonstration unless the mail implementation is moved to an HTTPS-based provider.
