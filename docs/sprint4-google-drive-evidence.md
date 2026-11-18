# Sprint 4 — Google Drive screenshot storage (no GitHub artifact quota)

This is an **optional storage provider** alongside the existing private S3 option. GitHub Actions still runs all 168 read-only Playwright assertions. The workflow writes pass/fail results to the job summary and uploads evidence folders to a Google Drive you authorize; no local browser test execution or GitHub artifact storage is required.

## One-time authorization (on your PC, not a 168-test run)

1. Install rclone from https://rclone.org/downloads/ on a PC with a browser. The setup needs only a short one-time OAuth authorization, not a browser-test run.
2. Run `rclone config`. Choose **n** (new remote), name exactly `bigbuckzdrive`, storage **Google Drive** (`drive`), leave custom client ID/secret blank, choose **full Drive access** (needed to create folders and upload), leave service account file empty, no advanced configuration, and **auto config yes** to authorize in your browser. Use the Google account where you want evidence stored. Save the remote. **Use a dedicated project Google account with limited data if possible**.
3. View the local rclone configuration file (usually `%APPDATA%\rclone\rclone.conf` on Windows). Copy **only** the complete `[bigbuckzdrive]` section, including `type = drive`, `scope` (if present), and `token = {...}`. Treat this as sensitive: the token grants access to your Google Drive.
4. GitHub repository **Settings → Secrets and variables → Actions → Secrets → New repository secret**:
   - Name: `BIGBUCKZ_GDRIVE_RCLONE_CONFIG`
   - Value: entire `[bigbuckzdrive]` configuration section including the token JSON, exactly as generated.
5. Under **Variables**, add:
   - `BIGBUCKZ_SPRINT4_EVIDENCE_DESTINATION` = `google-drive`
   - Optional `BIGBUCKZ_GDRIVE_EVIDENCE_FOLDER` = `BigBuckz/Sprint4` (default if omitted)
   - Keep `BIGBUCKZ_ENABLE_EVIDENCE_UPLOAD` unset or `false` to avoid the full GitHub artifact quota.
6. Merge the PR, then go to GitHub Actions → **Sprint 4 Browser Evidence (Read Only)** → **Run workflow**, choose `main`, enter `YES`.
7. After the workflow completes, check the **screenshots** job summary and the Google Drive folder:
   `My Drive/BigBuckz/Sprint4/run-<GitHub run ID>-attempt-<attempt>/`.

## Security and operational notes

- Don't paste the rclone token, Google credentials, or configuration into chat messages, Trello or tracked source files. Store it **only** in the GitHub Actions secret.
- Google Drive permissions are inherited from the authorized user. Keep the folder private or share only with the course team. Evidence may include student/user names, sample emails and financial figures.
- GitHub's workflow only uploads on a manual run explicitly confirmed with `YES`; pull request catalog checks never use the Google Drive secret.
- The destination uses a unique run/attempt prefix to avoid overwriting earlier successful evidence.
- The uploaded files include successful/failed screenshot images, HTML/JSON/JUnit test reports and individual evidence JSON. Failed setup/login cases may not have screenshots due to credential privacy safeguards.
- If OAuth expires or the account loses access, the upload step will fail and the job summary will still show test results.
- If evidence upload fails, rerun only after fixing storage authorization; each run's ephemeral files are not recoverable after the runner is destroyed.
- Do not use a service-account-only configuration with a personal My Drive account without verifying folder and storage permissions: OAuth user authorization is the supported setup for this runbook.
- For 168 screenshot tests, Google Drive upload time and quota limits apply; rclone's retry options handle transient errors but not exhausted Drive quota.
