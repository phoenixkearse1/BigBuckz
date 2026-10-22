# Controlled live account lifecycle evidence

This workflow intentionally **modifies your live Chart of Accounts** only when manually opted in.
It is not a substitute for a disposable environment.

## Before running
- Back up Supabase and confirm the deployed account validation is current.
- Use test Administrator credentials in Actions secrets.
- Confirm no account named **Office Technology Supplies** exists (active OR inactive).
- Run just once unless the prior account is deliberately renamed or an approved new unique fixture name is configured in the test.
- Ordinary PR checks never execute this test because they do not enable live mutations.

## How to run
In GitHub Actions > Sprint 2 Browser Evidence > Run workflow:
set **Run controlled live account lifecycle** to `YES`.
The workflow uses a single worker and prevents concurrent live runs.

## What happens
The test verifies category-prefix rejection with a real form submit; creates
Office Technology Supplies as a three-digit current asset with zero balance;
verifies audit CREATE/UPDATE events; edits; deactivates; reactivates; and finally
deactivates the test account, preserving audit history. Screenshots are captured
at each meaningful step. A failed run may still leave a test account in the
database; verify cleanup manually before rerunning.

**Manager/Accountant access tests** remain read-only and run with existing tests.
Other Sprint 2 requirements (e.g., balance protection, duplicate name/number,
full backend authorization and user-management flows) are not proven by this
single scenario. Do not describe the package as complete Sprint 2 coverage.

## Evidence
The Actions artifact contains `artifacts/evidence/TC-COA-006_...` with numbered
PNG files and the HTML/JUnit results. A failed test must not be presented as a pass.
