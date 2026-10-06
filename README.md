# BigBuckz

Big Buckz is a secure, role-based accounting web application being developed for SWE 4713 Application Domain, Section 01, Fall 2026.

The project is designed around the five required course sprints and focuses on core accounting workflows including user access management, chart of accounts maintenance, journal entry processing, ledger posting, financial reporting, and financial ratio dashboards.

## Team

- Phoenix Kearse — Team Lead, Database Design & Project Coordination
- Jaymin McCoy — Backend Development (Java / Spring Boot)
- Jay Jalla — Frontend Development
- Ananya Jha — Documentation, Research & Testing

## Technology Stack

- Frontend: HTML, CSS, JavaScript
- Backend: Java + Spring Boot
- Database: PostgreSQL
- Database Hosting: Supabase
- File Storage: Supabase Storage
- Hosting / Deployment: Render
- Source Control: GitHub
- IDE: Visual Studio Code
- Task Tracking: [Trello — SWE 4713 Accounting System Sprint 1 📚](https://trello.com/b/bTP0hVdA/swe-4713-accounting-system-sprint-1-%F0%9F%93%9A)
- Team Communication: GroupMe

## Project Architecture

```text
BigBuckz/
├── backend/                 # Spring Boot backend application
├── frontend/                # HTML/CSS/JavaScript frontend
├── database/                # SQL scripts, schema notes, migrations, seed data
├── tests/                   # Shared test plans, test data, and automated tests
├── docs/                    # Project documentation and development notes
├── .env.example             # Environment-variable template only
├── .gitignore
├── CONTRIBUTING.md
└── README.md
```

The folders are intentionally lightweight for now. Application code will be added after Sprint 1 work is divided among team members.

## Development Roles

The team will collaborate across the project, but the current primary ownership areas are:

- **Database / Coordination:** Phoenix
- **Backend:** Jaymin
- **Frontend:** Jay
- **Documentation / Research / Testing:** Ananya

No one is limited to only their primary area. Cross-team support and review are expected throughout each sprint.

## Team Workflow

1. Pull the latest `main` branch before starting work.
2. Do not develop directly on `main`.
3. Create a feature branch for the assigned task.
4. Commit working checkpoints with clear messages.
5. Push the branch to GitHub.
6. Open a pull request into `main`.
7. Have another team member review the pull request when possible.
8. Resolve conflicts and retest before merging.

Example branch names:

```text
feature/login-ui
feature/user-authentication
feature/user-database
feature/admin-user-management
feature/password-reset
fix/login-validation
```

See `CONTRIBUTING.md` for the full workflow.

## Environment & Secrets

Local secrets and configuration values must be stored outside source control. Never commit passwords, Supabase credentials, API keys, database connection strings containing credentials, email credentials, or other sensitive values.

Use `.env.example` as a reference for the configuration names that may be needed locally or in deployment environments.

## Sprint Roadmap

### Sprint 1 — User Interface & Login Management
Secure user access for administrators, managers, and accountants, including login, account requests, password management, user administration, and role-based access.

### Sprint 2 — Chart of Accounts
View, add, edit, search, and deactivate financial accounts with event logging and appropriate permissions.

### Sprint 3 — Journalizing & Ledger
Create journal entries, support multiple debits and credits, route entries for manager approval or rejection, and post approved entries to ledgers.

### Sprint 4 — Adjusting Entries & Financial Reports
Support adjusting entries and generate trial balance, income statement, balance sheet, retained earnings statement, and related financial reporting.

### Sprint 5 — Ratios & Dashboard
Calculate and display financial ratios with color-coded indicators and complete integration of the application.

## Planned Schedule

The current project plan places Sprint 1 through early October, followed by the remaining sprints through December. Sprint boundaries may overlap as needed when integration, testing, or unfinished work carries into the following sprint.

## Quality & Project Expectations

- Test functionality during every sprint rather than only at the end.
- Validate role permissions and authentication behavior.
- Verify database relationships and accounting data integrity.
- Prevent duplicate accounts where required.
- Require balanced debits and credits before applicable journal entries are saved or posted.
- Confirm only approved entries post to the ledger.
- Test across common browsers and different screen sizes.
- Perform usability testing.
- Keep GitHub history and pull requests traceable.
- Include a **Clear All** control on applicable data-entry pages.
- Research and use appropriate PostgreSQL data types and field sizes rather than arbitrary values.

## Security & Confidentiality

- Passwords must be securely hashed and salted.
- Role-based access will separate administrator, manager, and accountant permissions.
- Development and testing will use sample data, not real client financial records.
- API keys, credentials, and environment variables must not be committed.
- Uploaded source documents will use controlled storage and authorized access.

## Project References

The team's formal proposal and presentation define the current scope, roles, architecture, sprint plan, quality approach, and technology decisions. GitHub should be treated as the implementation and version-control workspace, while [Trello](https://trello.com/b/bTP0hVdA/swe-4713-accounting-system-sprint-1-%F0%9F%93%9A) remains the primary task-tracking board.


## Sprint 1 Demo / Local Run Guide

Sprint 1 is fully integrated on `main`. The flow below is the recommended way to run the application locally for a class demo and cross-check the application against Supabase.

### 1. Pull the latest code

```powershell
cd C:\Users\<your-user>\BigBuckz
git checkout main
git pull origin main
```

### 2. Configure local environment variables

Set these variables in the **same PowerShell terminal that will run the backend**. Replace placeholders with your own local Supabase/Gmail values. Do not commit real credentials.

```powershell
$env:BIGBUCKZ_DB_URL="jdbc:postgresql://<supabase-db-host>:5432/postgres"
$env:BIGBUCKZ_DB_USERNAME="<database-username>"
$env:BIGBUCKZ_DB_PASSWORD="<database-password>"

$env:SUPABASE_URL="https://<project-ref>.supabase.co"
$env:SUPABASE_SERVICE_ROLE_KEY="<server-side-supabase-secret>"
$env:SUPABASE_PROFILE_BUCKET="profile-images"

$env:MAIL_HOST="smtp.gmail.com"
$env:MAIL_PORT="587"
$env:MAIL_USERNAME="<demo-email-address>"
$env:MAIL_PASSWORD="<gmail-app-password>"
```

For Gmail testing, use a Google **App Password**, not the normal account password.

### 3. Run the backend

```powershell
cd C:\Users\<your-user>\BigBuckz\backend
.\mvnw.cmd spring-boot:run
```

Expected backend URL:

```text
http://localhost:8080
```

For a final build/test check:

```powershell
.\mvnw.cmd clean test
```

A successful regression build should end with `BUILD SUCCESS`.

### 4. Run the frontend

Open a second PowerShell terminal:

```powershell
cd C:\Users\<your-user>\BigBuckz\frontend
python -m http.server 5500
```

Then open:

```text
http://localhost:5500
```

Keep both terminals open during the demo:

- Spring Boot backend: port `8080`
- Frontend static server: port `5500`

### 5. Recommended Sprint 1 demo flow

1. Sign in as an Administrator.
2. Show the live dashboard counts.
3. Open User Management and demonstrate:
   - create user
   - assign/change role
   - deactivate/reactivate
   - scheduled suspension
   - email user
4. Sign out and submit a new account request.
5. Sign back in as Administrator and approve/reject requests.
6. Show that Manager/Accountant users receive `Forbidden` for administrator-only functionality.
7. Demonstrate three failed logins causing suspension.
8. Demonstrate Forgot Password:
   - email + user ID verification
   - security questions
   - password-rule validation
   - password-history/reuse prevention
   - successful password reset
9. Open the All Users and Expired Password reports.
10. Show successful email delivery and the 3-day password-expiration notification.
11. Cross-check important results directly in Supabase.

### 6. Supabase database cross-checks

Open the Supabase project and use **SQL Editor**.

#### Users, roles, and statuses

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

Use this query to verify that create/edit/role/status changes made in the UI are actually persisted in PostgreSQL.

#### Password storage

```sql
SELECT
    id,
    username,
    password_hash
FROM users
ORDER BY id;
```

Expected: passwords are stored as BCrypt hashes, not plaintext.

#### Security-question answers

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

Expected: each configured answer is stored as a hash rather than plaintext.

#### Login-attempt audit

```sql
SELECT *
FROM login_attempts
ORDER BY attempted_at DESC;
```

Use this to verify successful/failed login activity and the three-failed-attempt suspension test.

#### Access requests

```sql
SELECT *
FROM user_requests
ORDER BY created_at DESC;
```

Use this to verify pending, approved, and rejected account requests.

#### Email audit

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

Expected: successfully delivered messages show `SENT`; failed delivery attempts are also retained for troubleshooting.

#### Expired passwords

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

The result should match the application's Expired Password Report.

### 7. Sprint 1 validation status

Sprint 1 was regression-tested after frontend/backend integration. The team confirmed the required authentication, user-management, access-request, password-recovery, security, reporting, email, suspension, and password-expiration flows. The Maven test suite also completed successfully before the Sprint 1 integration pull request was merged into `main`.

For QA evidence, use the team's Sprint 1 test matrix and screenshots alongside Supabase query results.
