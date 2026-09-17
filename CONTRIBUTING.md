# Contributing to BigBuckz

This repository is shared by the SWE 4713 BigBuckz project team. The goal of this workflow is to let multiple team members work safely without overwriting each other's changes.

## Before Starting Work

1. Make sure your local `main` branch is current.
2. Confirm which feature or task you are responsible for.
3. Create a new branch from the latest `main`.

Example branch names:

```text
feature/login-ui
feature/user-database
feature/admin-user-management
feature/password-reset
fix/login-validation
```

Use lowercase names and hyphens where possible.

## Branch Rules

- Do not develop directly on `main`.
- Keep one primary feature or fix per branch.
- Create branches from an up-to-date `main` branch.
- Do not commit passwords, API keys, connection strings containing credentials, or other secrets.

## Commits

Use short, descriptive commit messages that explain the change.

Examples:

```text
Add login page layout
Create user database model
Add password validation
Fix admin navigation
```

Commit working checkpoints rather than putting an entire sprint into one large commit.

## Pull Requests

When your assigned work is ready:

1. Push your branch to GitHub.
2. Open a pull request into `main`.
3. Give the pull request a clear title and short description of what changed.
4. Note anything the reviewer should test.
5. Resolve merge conflicts before merging.
6. Have another team member review the change when possible.
7. Merge only when the feature is ready to become part of the shared application.

## Keeping Your Branch Current

If `main` changes while you are working, update your branch before opening or merging the pull request. Test your work again after resolving any conflicts.

## Local Configuration

Create your own `.env` file for local settings. The `.env` file is ignored by Git and must never be committed.

Copy the variable names from `.env.example` and fill in your own local values when those services are configured.

## Project Organization

- `app/` — application source files
- `app/templates/` — HTML templates
- `app/static/` — CSS, JavaScript, images, and other static files
- `tests/` — automated tests
- `docs/` — project/development documentation

Additional folders can be introduced as the Flask application architecture is finalized.
