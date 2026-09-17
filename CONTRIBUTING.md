# Contributing to BigBuckz

This repository is shared by the SWE 4713 Big Buckz project team. The workflow is designed to let multiple team members work safely on the same application while preserving a clear development history.

## Current Team Roles

- Phoenix Kearse — Team Lead, Database Design & Project Coordination
- Jaymin McCoy — Backend Development (Java / Spring Boot)
- Jay Jalla — Frontend Development
- Ananya Jha — Documentation, Research & Testing

These are primary ownership areas, not hard boundaries. Team members may support other areas as needed.

## Before Starting Work

1. Make sure your local `main` branch is current.
2. Confirm the Trello task or sprint item you are responsible for.
3. Create a new branch from the latest `main`.
4. Keep your branch focused on one feature, fix, or closely related task.

Example branch names:

```text
feature/login-ui
feature/user-authentication
feature/user-database
feature/admin-user-management
feature/password-reset
feature/account-request
fix/login-validation
```

Use lowercase names and hyphens where possible.

## Branch Rules

- Do not develop directly on `main`.
- Keep one primary feature or fix per branch.
- Create branches from an up-to-date `main` branch.
- Do not commit secrets or production credentials.
- Do not combine unrelated sprint work into one branch.
- If work crosses frontend, backend, and database layers, coordinate with the owners of those areas before merging.

## Repository Areas

- `backend/` — Java / Spring Boot backend code
- `frontend/` — HTML, CSS, JavaScript, and UI assets
- `database/` — PostgreSQL schema, SQL scripts, migrations, seed/test data notes
- `tests/` — shared test assets, automated tests, and test documentation
- `docs/` — technical documentation, architecture notes, sprint notes, and project artifacts intended for version control

## Commits

Use short, descriptive commit messages that explain what changed.

Examples:

```text
Add login page layout
Create user authentication endpoint
Add users and roles schema
Add password validation rules
Fix admin navigation
```

Commit working checkpoints rather than placing an entire sprint into one large commit.

## Pull Requests

When assigned work is ready:

1. Pull or merge the latest `main` into your feature branch if needed.
2. Test your work again.
3. Push your branch to GitHub.
4. Open a pull request into `main`.
5. Use a clear title and summarize what changed.
6. Note what should be tested by the reviewer.
7. Have another team member review the change when possible.
8. Resolve conflicts and requested changes before merging.
9. Merge only when the work is stable enough to become part of the shared application.

## Keeping Your Branch Current

If `main` changes while you are working, update your branch before opening or merging the pull request. Retest after resolving conflicts, especially when database contracts, backend endpoints, or shared frontend components have changed.

## Database Changes

Database work should be traceable. When changing a table or relationship:

- document the reason for the change;
- use appropriate PostgreSQL types and realistic field sizes;
- preserve primary/foreign-key integrity;
- update dependent backend code as needed;
- avoid making breaking schema changes without telling the team;
- add or update migration/schema scripts in `database/` when implementation begins.

## Frontend Expectations

- Follow the approved white/blue Big Buckz design direction.
- Keep navigation and page layout consistent.
- Include a **Clear All** control on applicable data-entry pages.
- Consider desktop, tablet, and common browser behavior.
- Coordinate with backend/database owners before assuming field names or API contracts.

## Testing & Definition of Done

A feature is not considered complete only because it runs once. Before merging, verify the applicable items:

- expected functionality works;
- invalid input is handled appropriately;
- role permissions are respected;
- database data remains valid;
- accounting rules are preserved where applicable;
- dependent pages/endpoints still work;
- defects found during testing are corrected and retested.

## Secrets & Local Configuration

Never commit passwords, API keys, Supabase credentials, email credentials, or connection strings containing secrets.

Use local environment variables and the names documented in `.env.example`. Production/deployment secrets will be configured through the relevant hosting service rather than committed to GitHub.

## Project Tracking

Trello is the primary task-tracking board. GitHub branches, commits, and pull requests should correspond clearly to assigned work so progress and responsibility remain traceable.
