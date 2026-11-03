# BigBuckz

BigBuckz is a secure, role-based accounting web application being developed for SWE 4713 Application Domain, Section 01, Fall 2026.

Sprint 1 covers authentication, user administration, account requests, password recovery, account status/suspension, reporting, email workflows, and role-based access for Administrators, Managers, and Accountants.

## Sprint 2 status

The current Sprint 2 work adds Chart of Accounts backend validation, category prefixes
(Asset 1, Liability 2, Equity 3, Revenue 4, Expense 5), search/filtering, current-session
role/status checks, account-only CSRF protection, readable errors, and verified PostgreSQL
audit triggers. The professor has now confirmed exactly ten account-number digits; no universal 50-point rule is imposed;
the initial manually entered accounts must be spaced by 50.

Latest recorded local verification (2026-10-17): **225 backend tests passed** on Java 21
with disposable PostgreSQL, plus **21 frontend transport tests**. These results do not
establish hosted deployment, browser acceptance, or completed account-to-ledger navigation.
The checked-out frontend has no Chart of Accounts screen or ledger route yet.

The team manually enters the 22 required accounts; no automatic provisioning is required.
Account-click navigation to the selected account's ledger is required; journal entries,
posting, and transaction processing are outside this sprint. Jay owns UI/routing, Phoenix
owns navigation data/final integration, Jaymin supports backend rules, and Ananya owns
team acceptance evidence.

- [Account API and CSRF contract](docs/sprint-2-account-api.md)
- [Isolated backend verification](tests/README.md)

## Professor feedback and sprint planning

The project objectives include accurate journalizing, manager approval, account ledgers,
**adjusted trial balance** and **post-closing trial balance** reconciliation,
and downloadable reports. The Sprint 3 Playwright run verifies the solved source
data and ledger workflows; individual report screens require separate UI verification.

- [Professor feedback response tracker](docs/professor-feedback-response.md)
- [Overlapping high-level and detailed Gantt planning views](docs/sprint-feedback-gantt.md)

The professor confirmed exactly ten digits. Use the guarded [ten-digit migration](docs/ten-digit-account-number-migration.md)
with a database backup and coordinated backend/frontend deployment. The migration
preserves account IDs and journal/ledger relationships; do not rerun live journal tests.

## Team

- Phoenix Kearse — Team Lead, Database Design & Project Coordination
- Jaymin McCoy — Backend Development (Java / Spring Boot)
- Jay Jalla — Frontend Development
- Ananya Jha — Documentation, Research & Testing

Although the team has primary role areas, Sprint 1 was completed collaboratively. Implementation, integration, testing, review, and troubleshooting were shared across the team.

## Technology Stack

- Frontend: HTML, CSS, JavaScript
- Backend: Java 21 + Spring Boot
- Database: PostgreSQL
- Database Hosting: Supabase
- File Storage: Supabase Storage
- Hosting / Deployment: Render
- Source Control: GitHub
- Task Tracking: Trello
- Team Communication: GroupMe

## Project Architecture

```text
BigBuckz/
├── backend/                 # Spring Boot REST API
├── frontend/                # Static HTML/CSS/JavaScript frontend
├── database/                # PostgreSQL schema and supporting SQL
├── tests/                   # Shared test assets
├── docs/                    # Project documentation
├── .env.example             # Environment-variable names only
├── CONTRIBUTING.md
└── README.md
```

Runtime architecture:

```text
Browser
   ↓
BigBuckz Frontend
   ↓
Spring Boot API
   ↓
Supabase PostgreSQL
   └── Supabase Storage
```

## Hosted Application

### Frontend

https://bigbuckz-frontend.onrender.com/index.html

### Backend API

https://bigbuckz.onrender.com

The backend root URL does not have a page mapped to `/`, so opening the backend URL directly may display a Spring Boot 404/Whitelabel page. That is expected. The frontend communicates with the backend through `/api/...` endpoints.

### Hosted behavior

The hosted application uses:

```text
Render Static Site
https://bigbuckz-frontend.onrender.com
        ↓
Render Spring Boot Web Service
https://bigbuckz.onrender.com
        ↓
Supabase PostgreSQL / Storage
```

The Render backend is currently on a free service. It can spin down after inactivity, so the first request after a period of no use can take longer while the backend wakes up. Before a class demo, open the site and log in a few minutes early.

### Hosted email

Hosted email delivery uses Resend over HTTPS. The local backend can use Resend as well, or fall back to Gmail SMTP when Resend is not configured.

Email configuration values must stay in backend environment variables and must never be committed to GitHub.

## Local vs Hosted Runs

| Area | Local | Hosted |
| --- | --- | --- |
| Frontend | `http://localhost:5500` | `https://bigbuckz-frontend.onrender.com` |
| Backend | `http://localhost:8080` | `https://bigbuckz.onrender.com` |
| Database | Supabase PostgreSQL | Supabase PostgreSQL |
| Storage | Supabase Storage | Supabase Storage |
| Email | Resend or Gmail SMTP fallback | Resend over HTTPS |
| Startup | Manually start backend + frontend | Open the hosted frontend |
| First request | Immediate if running | May have a cold-start delay |

The frontend automatically detects localhost. When opened on localhost it calls `http://localhost:8080`; when hosted it calls the Render backend.

## Local Setup

### 1. Start from the team baseline

For a fresh checkout, follow the team's branch workflow. When resuming saved Sprint 2
work, check `git status` and preserve your saved work before switching branches or pulling;
keep existing uncommitted work on its feature branch.

### 2. Configure backend environment variables

Set these in the **same PowerShell window used to start the backend**.

```powershell
$env:BIGBUCKZ_DB_URL="jdbc:postgresql://<database-host>:5432/postgres"
$env:BIGBUCKZ_DB_USERNAME="<database-username>"
$env:BIGBUCKZ_DB_PASSWORD="<database-password>"

$env:SUPABASE_URL="https://<project-ref>.supabase.co"
$env:SUPABASE_SERVICE_ROLE_KEY="<server-side-service-role-key>"
$env:SUPABASE_PROFILE_BUCKET="profile-images"

# Optional local email configuration
$env:RESEND_API_KEY="<approved-local-key>"
$env:RESEND_FROM_EMAIL="BigBuckz <onboarding@resend.dev>"

# Or use the existing Gmail SMTP fallback instead
$env:MAIL_HOST="smtp.gmail.com"
$env:MAIL_PORT="587"
$env:MAIL_USERNAME="<gmail-address>"
$env:MAIL_PASSWORD="<gmail-app-password>"

$env:BIGBUCKZ_CORS_ORIGINS="http://localhost:5500,http://127.0.0.1:5500"
$env:SESSION_COOKIE_SAME_SITE="lax"
$env:SESSION_COOKIE_SECURE="false"
```

Never commit real passwords, service-role keys, database credentials, or Gmail App Passwords.

For a local machine that cannot reach the Supabase direct IPv6 endpoint, use the project's **Supabase Session Pooler** host and pooler username instead.

### 3. Start the backend

```powershell
cd C:\Users\<your-user>\BigBuckz\backend
.\mvnw.cmd spring-boot:run
```

Expected API base:

```text
http://localhost:8080
```

To run the test suite:

```powershell
.\mvnw.cmd clean test
```

The ordinary suite skips the optional PostgreSQL cases; it does not verify database
triggers. Follow the [test instructions](tests/README.md) to reproduce
the complete 225-case run against a disposable local database, without shared credentials.

A successful build ends with:

```text
BUILD SUCCESS
```

### 4. Start the frontend

Open a second PowerShell window:

```powershell
cd C:\Users\<your-user>\BigBuckz\frontend
python -m http.server 5500
```

Open:

```text
http://localhost:5500
```

Keep both terminals running while using the local application.

## Render Deployment Configuration

The repository is configured so both Render services can deploy from `main`.

### Backend Web Service

- Type: Web Service
- Runtime: Docker
- Root directory: `backend`
- Dockerfile: `backend/Dockerfile`
- Backend URL: `https://bigbuckz.onrender.com`

Required backend environment-variable names:

```text
BIGBUCKZ_DB_URL
BIGBUCKZ_DB_USERNAME
BIGBUCKZ_DB_PASSWORD
SUPABASE_URL
SUPABASE_SERVICE_ROLE_KEY
SUPABASE_PROFILE_BUCKET
RESEND_API_KEY
RESEND_FROM_EMAIL
MAIL_HOST
MAIL_PORT
MAIL_USERNAME
MAIL_PASSWORD
BIGBUCKZ_CORS_ORIGINS
SESSION_COOKIE_SAME_SITE
SESSION_COOKIE_SECURE
```

Hosted authentication uses cross-origin session cookies. Render should use:

```text
SESSION_COOKIE_SAME_SITE=none
SESSION_COOKIE_SECURE=true
```

`BIGBUCKZ_CORS_ORIGINS` should include the hosted frontend URL. Localhost origins can also be included if desired.

For Render, use the Supabase **Session Pooler** JDBC host rather than the direct database host when IPv4 compatibility is required.

### Frontend Static Site

- Type: Static Site
- Root directory: `frontend`
- Build command: none
- Publish directory: `.`
- Frontend URL: `https://bigbuckz-frontend.onrender.com`

The frontend does not require secret environment variables.

## Sprint 1 Functionality

Sprint 1 currently includes:

- Administrator, Manager, and Accountant login
- Role-based authorization
- Live dashboard counts
- Administrator Create User
- User editing and role changes
- Activate/deactivate users
- Scheduled suspension
- Automatic suspension after three failed logins
- Account request submission
- Administrator approval/rejection
- Security questions
- Forgot-password flow
- Password validation
- Password-history/reuse prevention
- BCrypt password hashing
- Profile-image support through Supabase Storage
- All Users report
- Expired Password report
- Administrator-to-user email workflow
- 3-day password-expiration notification logic
- Database-backed audit/persistence tables

## Recommended Sprint 1 Demo Flow

1. Open the hosted frontend or start the local environment.
2. Log in as an Administrator.
3. Show the live dashboard.
4. Open User Management.
5. Create a user and assign a role.
6. Edit a user.
7. Deactivate/reactivate a user.
8. Demonstrate suspension.
9. Submit a new account request.
10. Approve/reject the request as Administrator.
11. Log in as Manager/Accountant and show administrator restrictions.
12. Demonstrate failed-login suspension.
13. Demonstrate Forgot Password and security questions.
14. Show password rules/history.
15. Open All Users and Expired Password reports.
16. Demonstrate hosted email delivery through Resend.
17. Cross-check changes directly in Supabase.

## Supabase Verification Queries

### Users / roles / status

```sql
SELECT
    u.id,
    u.username,
    u.first_name,
    u.last_name,
    u.email,
    r.name AS role,
    u.account_status,
    u.failed_login_attempts,
    u.suspension_start,
    u.suspension_end,
    u.password_expires_at,
    u.created_at
FROM users u
JOIN roles r ON u.role_id = r.id
ORDER BY u.created_at DESC;
```

### Password hashing

```sql
SELECT id, username, password_hash
FROM users
ORDER BY id;
```

Passwords should appear as BCrypt hashes rather than plaintext.

### Security-question answers

```sql
SELECT
    u.username,
    sq.question,
    usa.answer_hash
FROM user_security_answers usa
JOIN users u ON usa.user_id = u.id
JOIN security_questions sq
    ON usa.security_question_id = sq.id
ORDER BY u.id, sq.id;
```

### Login attempts

```sql
SELECT *
FROM login_attempts
ORDER BY attempted_at DESC;
```

### Account requests

```sql
SELECT *
FROM user_requests
ORDER BY created_at DESC;
```

### Email audit

```sql
SELECT
    id,
    user_id,
    email_type,
    recipient_email,
    subject,
    sent_at,
    delivery_status
FROM email_log
ORDER BY sent_at DESC;
```

### Expired passwords

```sql
SELECT
    id,
    username,
    first_name,
    last_name,
    email,
    password_expires_at
FROM users
WHERE password_expires_at < NOW()
ORDER BY password_expires_at;
```

## Sprint 1 Validation Status

Sprint 1 was regression-tested after frontend/backend integration. The final QA matrix reached 75/75 passing test cases, the Maven clean test completed with `BUILD SUCCESS`, and the hosted frontend/backend/database flow was manually verified against Supabase.

## Team Workflow

**Do not develop or upload files directly to `main`.** The `main` branch is the shared, deployable version of BigBuckz and Render deploys from it.

Required workflow:

1. Pull the latest `main`.
2. Create a dedicated feature/fix branch.
3. Run the backend and frontend locally.
4. Run isolated tests first. Coordinate any shared Supabase writes and fixture lifecycle
   with the user/database owner; do not run migrations or destructive cleanup unapproved.
5. Run the Maven test suite.
6. Bring the newest `main` into the branch and retest.
7. Push the branch and open a pull request.
8. Document frontend, backend, database, Storage, and email testing performed.
9. Merge only after the change works seamlessly across the affected layers.
10. An approved deployment owner verifies the hosted Render deployment after merge.

Team members do **not** need Render access for development. Local testing uses `http://localhost:5500` → `http://localhost:8080` → Supabase.

See [CONTRIBUTING.md](CONTRIBUTING.md) for the exact commands, local environment setup, testing checklist, PR requirements, and merge rules.

## Security Notes

- Never commit passwords or secret keys.
- Passwords are stored as BCrypt hashes.
- Server-side Supabase service-role keys belong only in backend environment variables.
- Render/Supabase/Gmail secrets should remain in service configuration, not source control.
