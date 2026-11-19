# Sprint 4 — Windows local screenshots and email delivery diagnosis

## One-time setup

You do **not** need to run any Spring Boot server, PostgreSQL database or frontend locally. The tests target the existing live Render frontend/backend, and screenshot files are written to your Windows PC.

1. Install Node.js LTS (includes `npm` and `npx`), Git, and GitHub CLI `gh`.
2. Open Windows PowerShell (regular user account, no administrator required).
3. Run:
   ```powershell
   cd "$HOME\Downloads"
   gh repo clone phoenixkearse1/BigBuckz
   cd BigBuckz
   ```
   If already cloned, run `git pull origin main` from the existing BigBuckz directory instead.
4. Run:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\run-sprint4-evidence-windows.ps1
   ```
5. The script prompts for the **Administrator**, **Manager** and **Accountant** demo-account usernames/passwords. Enter the same credentials used in GitHub Actions. Nothing is committed to GitHub and passwords aren't printed. No additional setup or local backend is required.

## Output

The script always saves evidence when Playwright has produced an output directory, **even if some assertions fail**.

- Uncompressed: `BigBuckz\tests\e2e\artifacts\sprint4\`
- ZIP: `BigBuckz\sprint4-evidence-exports\BigBuckz_Sprint4_Evidence_YYYYMMDD-HHMMSS.zip`
- Report: `artifacts\sprint4\html-report\index.html`
- Results: `artifacts\sprint4\results.json` and `results.xml`
- Case screenshots: `artifacts\sprint4\evidence\TC-S4-RD-001\...`

Do not publish raw evidence containing user names, credentials, or accounting data to a public repository. Share the ZIP only with the course team/instructor.

## Useful command options

To skip npm/browser install on later runs:
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\run-sprint4-evidence-windows.ps1 -SkipInstall
```

If an endpoint changes:
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\run-sprint4-evidence-windows.ps1 -FrontendUrl "https://bigbuckz-frontend.onrender.com" -ApiUrl "https://bigbuckz.onrender.com"
```

The runner is deliberately **read-only**: it does not send mail, create adjusting entries, approve/reject journals or post to the ledger. The 70 write-gated matrix cases must still be executed separately under controlled test conditions. You do not need to disable working on your PC, but the headless browser run will consume some CPU/RAM.

## Email Users — reason the error remains after the API error-handling fix

The updated endpoint now correctly shows `503 Email delivery is unavailable` when the provider fails. This is not proof the provider can deliver messages.

`EmailService.java` is configured to use Resend when `RESEND_API_KEY` exists. Its **default sender** is `BigBuckz <onboarding@resend.dev>`, a testing-only sender that can send **only** to the address on the Resend account. This exactly fits the observed symptom: Phoenix Admin recipient works but other addresses, including a real university address, are rejected.

**Fix deliverability in Render and Resend:**

1. Open Resend dashboard → Domains. Verify a domain **you control**. Add required DNS records at the domain registrar until its status is Verified.
2. In Render backend service → Environment, set `RESEND_FROM_EMAIL` to e.g. `BigBuckz <notifications@your-verified-domain.example>` **using your actual verified domain, not this placeholder**. Keep `RESEND_API_KEY` in Render secrets. The sender must belong to the verified domain under the account owning that key.
3. Redeploy the Render backend and send one harmless message to a real, consented non-owner recipient; check Resend logs and recipient inbox/spam.
4. Inspect Render backend logs when a send fails. The updated code logs a safe line such as `Email delivery rejected: provider=Resend, errorType=IllegalStateException, detail=Resend email API returned HTTP 403`. It does not expose API keys, recipient addresses, email bodies, or raw provider responses.
5. A demo `.test` address cannot receive real mail: the endpoint intentionally blocks those and requests a real recipient address.

If you don't own a domain, verified sender delivery requires choosing a mail service/configuration that you legitimately control; **no code-only change can bypass Resend's sender restrictions**. Do not change the university recipient's email just to force a pass.

The updated HTTP error handling is already deployed; this PR adds **diagnostic logging** and the one-command local evidence runner.
