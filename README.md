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
