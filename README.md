# BigBuckz

Accounting software application developed for SWE 4713 Application Domain – Fall 2026.

## Project Status

Repository setup is complete. Feature development will begin after Sprint 1 work is divided among team members.

## Planned Technology Stack

- Frontend: HTML, CSS, JavaScript
- Backend: Python with Flask
- Database: PostgreSQL
- Version Control: Git and GitHub
- Testing: Python/Flask test tooling as the project develops

## Repository Structure

```text
BigBuckz/
├── app/
│   ├── templates/
│   └── static/
├── tests/
├── docs/
├── .env.example
├── .gitignore
├── CONTRIBUTING.md
├── README.md
└── requirements.txt
```

The folders are intentionally lightweight for now. Application code will be added after responsibilities are assigned.

## Team Workflow

1. Pull the latest version of `main` before starting work.
2. Do not develop directly on `main`.
3. Create a feature branch for assigned work, for example:
   - `feature/login-ui`
   - `feature/user-database`
   - `feature/admin-user-management`
   - `feature/password-reset`
4. Make focused commits with clear messages.
5. Push the feature branch to GitHub.
6. Open a pull request into `main`.
7. Have another team member review the pull request before merging when possible.
8. Resolve merge conflicts on the feature branch before merging into `main`.

See `CONTRIBUTING.md` for additional workflow details.

## Environment Variables

Local secrets and configuration values should be stored in a local `.env` file. Never commit real passwords, API keys, database credentials, or email credentials.

Use `.env.example` as the shared template for required configuration names.

## Sprint 1

Sprint 1 focuses on the user interface and user/login management module. Individual Sprint 1 responsibilities and feature branches will be created after the team divides the work.
