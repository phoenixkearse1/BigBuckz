# BigBuckz Backend

Java 21 / Spring Boot backend for BigBuckz.

The backend provides the REST API, authentication and authorization, user administration, account requests, password recovery, password-expiration logic, reporting, email integration, audit persistence, and Supabase Storage support.

## Runtime URLs

Local:

```text
http://localhost:8080
```

Hosted:

```text
https://bigbuckz.onrender.com
```

Opening the hosted backend root URL can return a 404/Whitelabel page because there is no UI mapped to `/`. This is expected. The frontend calls REST endpoints under `/api/...`.

## Local Startup

Set the required variables in the same terminal used to run Spring Boot:

```powershell
$env:BIGBUCKZ_DB_URL="jdbc:postgresql://<database-host>:5432/postgres"
$env:BIGBUCKZ_DB_USERNAME="<database-username>"
$env:BIGBUCKZ_DB_PASSWORD="<database-password>"

$env:SUPABASE_URL="https://<project-ref>.supabase.co"
$env:SUPABASE_SERVICE_ROLE_KEY="<service-role-key>"
$env:SUPABASE_PROFILE_BUCKET="profile-images"

# Preferred HTTPS email provider
$env:RESEND_API_KEY="<approved-local-key>"
$env:RESEND_FROM_EMAIL="BigBuckz <onboarding@resend.dev>"

# Optional SMTP fallback
$env:MAIL_HOST="smtp.gmail.com"
$env:MAIL_PORT="587"
$env:MAIL_USERNAME="<gmail-address>"
$env:MAIL_PASSWORD="<gmail-app-password>"

$env:BIGBUCKZ_CORS_ORIGINS="http://localhost:5500,http://127.0.0.1:5500"
$env:SESSION_COOKIE_SAME_SITE="lax"
$env:SESSION_COOKIE_SECURE="false"
```

Then:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Run tests with:

```powershell
.\mvnw.cmd clean test
```

## Database Connections

The backend connects to Supabase PostgreSQL through:

```properties
spring.datasource.url=${BIGBUCKZ_DB_URL}
spring.datasource.username=${BIGBUCKZ_DB_USERNAME}
spring.datasource.password=${BIGBUCKZ_DB_PASSWORD}
```

A local machine can use the direct Supabase PostgreSQL endpoint when its network supports it.

The Render deployment uses the Supabase **Session Pooler** because the direct Supabase database endpoint can require IPv6. The pooler uses an IPv4-compatible hostname and a username in the form:

```text
postgres.<project-ref>
```

Do not put database passwords in source control.

## Hosted Render Setup

Backend deployment configuration:

- Service type: Web Service
- Runtime: Docker
- Root directory: `backend`
- Dockerfile: `Dockerfile`
- Branch: `main`
- URL: `https://bigbuckz.onrender.com`

Render assigns the runtime port through `PORT`. The application uses:

```properties
server.port=${PORT:8080}
```

### CORS

The hosted frontend is a separate origin, so the backend reads allowed origins from:

```text
BIGBUCKZ_CORS_ORIGINS
```

Example:

```text
https://bigbuckz-frontend.onrender.com,http://localhost:5500,http://127.0.0.1:5500
```

### Session cookies

Local HTTP:

```text
SESSION_COOKIE_SAME_SITE=lax
SESSION_COOKIE_SECURE=false
```

Hosted HTTPS:

```text
SESSION_COOKIE_SAME_SITE=none
SESSION_COOKIE_SECURE=true
```

The hosted values are necessary so the browser can send the Spring `JSESSIONID` cookie from the Render frontend to the Render backend.

## Email

Hosted BigBuckz email uses Resend over HTTPS when `RESEND_API_KEY` is configured.

The backend keeps the existing Gmail SMTP flow as a fallback for local development when Resend is not configured.

Typical Resend variables:

```text
RESEND_API_KEY
RESEND_FROM_EMAIL
```

Never commit either provider's credentials. Email-provider values belong only in backend environment configuration.

## Docker

The Render backend is built from `backend/Dockerfile`.

The Docker build:

1. Uses Java 21.
2. Copies the backend project.
3. Runs the Maven package build.
4. Copies the generated Spring Boot JAR into the runtime image.
5. Starts the application with `java -jar app.jar`.

## Security

- Passwords are BCrypt-hashed.
- Administrative endpoints are protected through Spring Security.
- Authentication state is stored in an HTTP session.
- CORS allows only configured frontend origins.
- Secrets are supplied through environment variables.
- Supabase service-role credentials must never be exposed to frontend JavaScript.
