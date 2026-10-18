# Tests

Shared testing assets for BigBuckz. Primary group test-plan, acceptance and demo-evidence
owner: Ananya Jha. Jaymin's backend regressions live under `backend/src/test/java`.

## Sprint 2 automated checks

Latest recorded local results (2026-10-17): **225 backend cases passed**, including
**42 real PostgreSQL cases**, plus **21 frontend helper cases**.

From `backend`, use Java 21:

```sh
./mvnw clean test
```

This ordinary run uses mocks/H2 and skips the 42 optional PostgreSQL cases.
To include them, use a disposable local PostgreSQL instance; no shared credentials or
running application are needed. From the project root, create the dedicated container:

```sh
docker run --detach --name bigbuckz-sprint2-tests \
  --publish 127.0.0.1:55432:5432 \
  --env POSTGRES_DB=bigbuckz_sprint2_test \
  --env POSTGRES_PASSWORD=sprint2-test-only postgres:17

docker exec bigbuckz-sprint2-tests pg_isready -U postgres -d bigbuckz_sprint2_test
```

The password is a disposable fixture, not an application credential. If this container
already exists, start it with `docker start bigbuckz-sprint2-tests` instead of creating
another. Wait until `pg_isready` accepts connections, then run from `backend` with Java 21:

```sh
./mvnw clean test -Dsprint2.postgres.url=jdbc:postgresql://127.0.0.1:55432/bigbuckz_sprint2_test
```

The opt-in URL must use exactly `127.0.0.1`, an explicit port, and database name
`bigbuckz_sprint2_test`. The test uses fixed fixture credentials and unique temporary
schemas, executes the real account SQL, and removes only its own schemas. Never target
shared Supabase or substitute production credentials. Inspect `backend/target/surefire-reports`
for failures/errors/skips; a normal build without this property does not verify triggers.
When finished, preserve the disposable container by stopping it:

```sh
docker stop bigbuckz-sprint2-tests
```

From the project root, with Node 24:

```sh
node --test tests/frontend/account-csrf.test.mjs
```

These 21 mocked-fetch cases verify CSRF-aware account transport, not live browser UI.
The Java suite covers current-role sessions, account authorization/CSRF, input validation,
service behavior, constraints, search/filter/order, persistence, and audit snapshots.

## Manual acceptance and legacy script

Manual acceptance remains team-owned: verify actual account UI, role/session/CSRF
behavior, search/filtering, monetary display, audit history, all 22 manually entered
accounts and the selected-account ledger destination. Jay owns UI, Phoenix final
integration, Ananya acceptance evidence, and Jaymin backend support. Use the shared
[account API contract](../docs/sprint-2-account-api.md) for expected backend behavior.

- `sprint2_account_api_smoke.ps1` — legacy write-based script, **not runtime verified**.
  It now bootstraps CSRF, but its Asset fixture starts with 9 and conflicts with prefix 1.
  Do not execute unchanged or target shared data; revise fixtures only for an approved
  isolated scenario if this alternative script is needed.

Do not claim navigation/browser/hosted CI is verified from isolated tests. Journal posting
and automatic account provisioning are outside Sprint 2.
