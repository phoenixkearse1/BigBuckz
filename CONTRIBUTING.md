# Contributing to BigBuckz

This repository is shared by the SWE 4713 Big Buckz project team. The goal of this workflow is to let everyone work independently without breaking the shared application or the hosted demo.

## Team

- Phoenix Kearse — Team Lead, Database Design & Project Coordination
- Jaymin McCoy — Backend Development (Java / Spring Boot)
- Jay Jalla — Frontend Development
- Ananya Jha — Documentation, Research & Testing

Primary ownership areas help organize work, but every change must be tested as part of the full application before it reaches `main`.

# Required Development Workflow

## 1. Never work directly on `main`

`main` is the shared, deployable version of BigBuckz. Render deploys from `main`, so a direct push can immediately change the hosted application.

Always start by updating your local copy:

```powershell
cd C:\Users\<your-user>\BigBuckz

git checkout main
git pull origin main
```

Then create a feature or fix branch:

```powershell
git checkout -b feature/<short-description>
```

Examples:

```text
feature/chart-of-accounts
feature/report-filters
feature/user-search
fix/password-reset-validation
fix/dashboard-layout
docs/sprint-2-plan
```

## 2. Work only on your branch

Make your changes on the feature branch.

Check your branch before committing:

```powershell
git branch --show-current
git status
```

Commit small, understandable checkpoints:

```powershell
git add .
git commit -m "Add report filters"
```

Do not upload or replace the full frontend/backend from an older local copy. Only commit the files intentionally changed for the feature or fix.

## 3. Keep your branch current with `main`

Before final testing and before opening a pull request:

```powershell
git checkout main
git pull origin main

git checkout feature/<your-branch>
git merge main
```

Resolve any conflicts carefully.

After resolving conflicts, run the full test flow again. A conflict resolution can reintroduce old code or remove another teammate's work.

# Local Full-Stack Setup

Team members do not need Render access to develop and test BigBuckz. The normal development environment is:

```text
Local Browser
    ↓
http://localhost:5500
    ↓
Local Spring Boot Backend
http://localhost:8080
    ↓
Shared Supabase PostgreSQL / Storage
```

Because the frontend automatically detects localhost, local pages call the local backend instead of the Render backend.

## 1. Database access

Team members with approved Supabase Developer access can use the shared development database through Supabase.

Do not commit database passwords, API keys, service-role keys, or connection strings containing secrets.

For local backend development, obtain the approved project values through a secure team channel and set them only in your local terminal/environment.

Typical local variables:

```powershell
$env:BIGBUCKZ_DB_URL="jdbc:postgresql://<database-host>:5432/postgres"
$env:BIGBUCKZ_DB_USERNAME="<database-username>"
$env:BIGBUCKZ_DB_PASSWORD="<database-password>"

$env:SUPABASE_URL="https://<project-ref>.supabase.co"
$env:SUPABASE_PROFILE_BUCKET="profile-images"
```

If the feature uses Supabase Storage uploads, the backend also requires:

```powershell
$env:SUPABASE_SERVICE_ROLE_KEY="<backend-only-service-role-key>"
```

The service-role key is backend-only. Never place it in frontend JavaScript, HTML, screenshots, commits, or documentation containing real values.

If the direct Supabase database endpoint does not work on a local network, use the project's Supabase Session Pooler connection details instead.

## 2. Local session/CORS settings

Use these values for local development:

```powershell
$env:BIGBUCKZ_CORS_ORIGINS="http://localhost:5500,http://127.0.0.1:5500"
$env:SESSION_COOKIE_SAME_SITE="lax"
$env:SESSION_COOKIE_SECURE="false"
```

## 3. Local email

Hosted BigBuckz uses Resend over HTTPS. Local development can use either Resend or the existing SMTP fallback.

To test Resend locally:

```powershell
$env:RESEND_API_KEY="<your-approved-local-key>"
$env:RESEND_FROM_EMAIL="BigBuckz <onboarding@resend.dev>"
```

Or, when testing the SMTP fallback:

```powershell
$env:MAIL_HOST="smtp.gmail.com"
$env:MAIL_PORT="587"
$env:MAIL_USERNAME="<approved-test-email>"
$env:MAIL_PASSWORD="<app-password>"
```

If your feature does not involve email, email credentials are not required for basic frontend/backend/database testing.

## 4. Start the backend

Open PowerShell and set the environment variables in that same terminal.

Then:

```powershell
cd C:\Users\<your-user>\BigBuckz\backend
.\mvnw.cmd spring-boot:run
```

Expected backend:

```text
http://localhost:8080
```

Keep the terminal open.

## 5. Start the frontend

Open a second PowerShell window:

```powershell
cd C:\Users\<your-user>\BigBuckz\frontend
python -m http.server 5500
```

Open:

```text
http://localhost:5500
```

Keep both terminals open while testing.

# Required End-to-End Testing Before a Pull Request

A feature is not complete because one page looks correct or one endpoint returns successfully.

Before opening a pull request, test the complete path that applies to your change:

```text
Frontend UI
    ↓
JavaScript/API request
    ↓
Spring Boot controller/service
    ↓
Supabase PostgreSQL / Storage
    ↓
Backend response
    ↓
Frontend result
```

## Minimum checks

Every change should verify the applicable items:

- the page loads with no obvious console errors;
- the frontend calls the expected local backend endpoint;
- the backend starts without errors;
- `.\mvnw.cmd clean test` passes;
- database reads/writes appear correctly in Supabase;
- refreshing the page does not lose data that should persist;
- existing login/session behavior still works;
- role restrictions still work;
- invalid input produces a useful error;
- changes do not break unrelated existing pages;
- Storage uploads work when the feature uses Storage;
- email delivery works when the feature uses email;
- no secrets are present in the changed files.

For database-changing features, verify the data directly in Supabase before requesting a merge.

For UI-only changes, still test at least login, navigation, the changed page, and one dependent page.

# Pull Request Process

After end-to-end testing succeeds:

```powershell
git status
git push -u origin feature/<your-branch>
```

Then open a pull request into `main`.

The pull request should include:

- what was changed;
- why it was changed;
- frontend pages affected;
- backend endpoints/services affected;
- database tables affected;
- how the feature was tested;
- any known limitations.

Example test notes:

```text
Testing completed:
- Spring Boot started locally
- Maven clean test passed
- Login tested as ADMIN and ACCOUNTANT
- Create User tested from frontend through backend
- New database row verified in Supabase
- Refresh confirmed persistence
- Existing User Management and Reports pages retested
```

Do not merge a pull request only because GitHub says it has no merge conflicts.

A team member should review the PR when possible, and the author should complete the final end-to-end test after bringing in the newest `main`.

# Merge Rules

A pull request is ready to merge only when:

1. The branch is based on the latest `main`.
2. The feature works locally end to end.
3. Maven tests pass.
4. Supabase data behavior is verified when applicable.
5. Existing related features still work.
6. No secrets are included.
7. The PR clearly explains testing performed.
8. Conflicts have been resolved and retested.

After merge, Render may automatically redeploy `main`.

Team members without Render access should stop after successful local testing and PR review. Phoenix or another approved deployment owner can verify the hosted version after merge.

# After a Merge

Update your local copy before starting the next task:

```powershell
git checkout main
git pull origin main
```

Create a brand-new feature branch for the next item.

Do not continue new feature work on an already merged branch.

# Database Changes

Database work must be traceable.

When changing tables, constraints, relationships, or seed data:

- discuss the change with the team before making a breaking change;
- use appropriate PostgreSQL types and realistic field sizes;
- preserve primary/foreign-key integrity;
- update dependent backend entities/services/controllers;
- update dependent frontend fields when necessary;
- add/update SQL or migration documentation in `database/`;
- test existing data after the change;
- verify the final structure/data directly in Supabase.

Do not manually change the shared database in a way that the rest of the team cannot reproduce or understand.

# Frontend Expectations

- Keep the approved BigBuckz design consistent.
- Keep navigation and page layout consistent.
- Include **Clear All** on applicable data-entry forms.
- Use visible required-field indicators when appropriate.
- Keep clickable actions visually distinct.
- Test common desktop browser widths.
- Do not assume backend field names or endpoints without checking the current code.

# Security

Never commit:

- database passwords;
- Supabase service-role keys;
- API keys;
- Gmail/SMTP credentials;
- Resend API keys;
- Render environment values containing secrets.

Backend-only credentials must remain backend-only.

# Quick Checklist Before You Merge

```text
[ ] I created a feature/fix branch from current main
[ ] I did not work directly on main
[ ] I pulled/merged the newest main into my branch
[ ] The backend starts locally
[ ] Maven clean test passes
[ ] The frontend works at localhost:5500
[ ] Frontend + backend work together
[ ] Database changes were verified in Supabase
[ ] Storage/email were tested if my feature uses them
[ ] Existing related features still work
[ ] No secrets are committed
[ ] I opened a PR with clear testing notes
[ ] Another team member reviewed it when possible
[ ] I retested after resolving conflicts
```

# Project Tracking

Trello remains the primary task-tracking board. GitHub branches, commits, and pull requests should clearly correspond to assigned work so responsibility and progress remain traceable.
