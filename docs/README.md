# Documentation

Technical and project documentation for BigBuckz. Ananya Jha leads shared documentation
and acceptance evidence; backend-specific verification is tracked with Jaymin's work.

## Current Sprint 2 guides

- [Account API](sprint-2-account-api.md) — endpoints, roles, CSRF bootstrap, validation,
  errors, and account identity handoff.
- [Testing instructions](../tests/README.md) — ordinary and disposable PostgreSQL tests,
  frontend transport checks, evidence and limits.
- [Backend guide](../backend/README.md) — setup, validation/security behavior and handoff.
- [Frontend guide](../frontend/README.md) — transport integration and pending account UI.
- [Database guide](../database/README.md) — schema ownership and isolated verification.
- [Team-lead handoff](JAYMIN_SPRINT2_HANDOFF.md) — original pickup context; current API
  documentation and user-approved scope supersede historical blockers/test suggestions.

Official Sprint 2 feature requirements and the latest professor clarification outrank the
historical video. No arbitrary fixed digit count, automatic provisioning, or journal
posting is required. Account-to-ledger navigation is required: Jay owns clicks/routes,
Phoenix navigation data/final integration, Jaymin backend support, Ananya acceptance.

## Existing Sprint 1 guides

- [API contract](sprint-1-api-contract.md)
- [Demo evidence](DEMO_TEST_EVIDENCE.md)

Latest recorded verification: 225 backend and 21 frontend helper cases passing locally.
This is not evidence of hosted CI, deployed changes, or completed browser acceptance.
