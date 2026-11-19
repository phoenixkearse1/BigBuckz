# BigBuckz — November 10 and November 17 Professor Feedback

This document separates implemented corrections, non-destructive verification, and outstanding requirements. No changes are claimed to have passed live deployment until tested after merge.

## Patch coverage

| Feedback | Current implementation | Acceptance / remaining action |
|---|---|---|
| Show financial reports in-browser without download | **Implemented:** View PDF opens server-generated PDF in a new tab. | Manager opens all four previews; PDF bytes identical to Download; verify pop-up permissions. |
| Zero-balance accounts on financial statements | **Implemented:** Filter exact-zero rows in server-exported HTML/PDF; browser hides zero balances below half-cent, keeping summary from SQL unchanged. | Trial Balance, Income Statement and Balance Sheet omit zero rows; negative/contra balances stay; all totals reconcile. |
| Double-rule/underline final statements | **Implemented:** ruled totals in browser/HTML export and final PDF row (last statement line). | Check layout and page breaks with PDF screenshots. |
| PR next to Description | Previously implemented in ledger and Journal Detail. | Check each table heading and row order. |
| PR must be journal, not account # | **Implemented:** stable `JE-0001` formatting for PR across ledger, Journal Details, Journal Register, Event Logs; backend keeps numeric journal ID for joins and URLs. | Click every PR and reach originating journal. |
| Ending zeroes line up | **Implemented previously:** tabular-nums and consistent financial decimal alignment; strengthened final figure styling. | Test $0.00, $9.00, $1,000.00 in all journal views at 100% and mobile widths. |
| Event log changes more prominent | **Implemented:** stronger contrasting before/after backgrounds, left borders and font weight. | Change one test account; confirm changed keys obvious without depending solely on color. |
| View supporting documents without download | **Implemented:** View for PDF, PNG/JPEG, CSV/plain-text; Office formats intentionally remain download-only because no safe native renderer is available. | Verify secure preview and no cross-user access; do not preview HTML uploads. |
| UX graphs and bar charts | **Implemented:** accessible revenue/expense and balance-sheet summary comparison bars. | Verify figures match source amounts, including negative amounts and no data. |
| Compare statements to solved problem | **Added READ-ONLY audit:** `tests/sprint4_solved_problem_and_test_data_audit.sql` uses `tests/e2e/sprint3/solved-problem.json` (Addams & Family April 2010). | Run only against correct April 2010 period. Record mismatches before any cleanup. |
| Clear test data / statements wrong | **NOT automatically executed**: live entries may be posted and linked to audit/ledger. Script inventories candidates only. | Review specific journal IDs/periods against solved transactions; use permitted reversals or controlled fixture reload, never delete approved posts ad hoc. |
| Debit/credit requirements | Already enforced by journal submission + database validation for balanced debit and credit. | Negative tests prove no debit-only or credit-only posting. |
| Attach source documents | Attachment upload is already supported. | Whether a document must be mandatory for every journal submission needs confirmation; changing workflow validation could block legitimate transactions. |
| Don't allow editing titles | Page titles are non-editable headings; legitimate Admin chart-of-accounts name edits remain part of user maintenance. | Identify which specific title was editable before restricting unrelated account features. |
| Description appears at bottom only | Not changed: needs an identified screen/example so accounting lines are not silently restructured. | Review a professor screenshot to confirm whether this means journal descriptions beneath debit/credit lines or simply a form layout change. |
| Reports using financial ratios | Backlog: only compute when necessary denominators and source values exist; do not invent missing data. | Define a ratio/report catalog, sources and zero-denominator behavior for Sprint 5. |
| Additional Manager reports | Existing six+ report surfaces remain; do not create 100 arbitrary inaccurate reports. | Prioritize verified reports based on manager use cases and solved problem. |
| Multi-device final presentation | No automated change. | Verify phone, tablet and laptop at the final presentation. |
| Trello chart / Gantt review | Management task, not data mutation. | Refresh statuses and dependencies; export chart for final demo. |
| Usability and defect reports | Automated frontend tests are included; SWEBOK references below. | Run brief role-specific usability sessions and record defect ID, steps, expected, actual, severity, owner, fix, retest. |

## Authoritative solved-problem baseline

The repository's `tests/e2e/sprint3/solved-problem.json` identifies **Addams & Family Inc. Accounting Cycle, April 2010**. After adjusting journals and before closing:
- Adjusted trial balance debits / credits: **$36,195 each**
- Revenue **$13,425**, expenses **$8,900**, net income **$4,525**
- Assets **$26,795**, liabilities **$2,020**, equity **$24,775**
- Post-closing trial balance **$27,295** after closing steps

Those values are *not* baseline expectations for the unrelated November 2026 demo-report period. The correct testing process is separate periods and original journal entries, not an artificial opening balance to make the trial balance match.

## Email delivery — blocked on provider configuration, not fixed by another form patch

The Admin Email Users controller already returns a safe 503 instead of an unhandled 500, and refuses non-deliverable `.test` addresses. Real university recipients still fail because the default Resend sender is `BigBuckz <onboarding@resend.dev>`, a testing-only sender, unless `RESEND_FROM_EMAIL` has been overridden on Render.

A legitimate production fix requires:
1. Verify an owned domain in the Resend account associated with `RESEND_API_KEY`.
2. Set Render `RESEND_FROM_EMAIL=BigBuckz <notifications@your-verified-domain>`, using the actual verified sender; redeploy.
3. Use a real, consented destination; verify inbox delivery and Resend dashboard status, not only HTTP 200.
4. Check Render logs: the safe diagnostic records provider/HTTP status but no email addresses or private keys.
5. Confirm recipient address and sender domain are valid, then test Admin and Manager report delivery, both successful and failure cases.

Do **not** substitute regular SMTP on free Render web service: Render documents that its free services block outbound port 25, 465 and 587 (see https://render.com/docs/free). A paid instance or a properly supported alternative HTTPS email API would be needed if not using Resend's verified-domain path. No code can override a third-party provider's verification policy.

## Software quality references supplied with the course

- **SWEBOK Guide V4 Webinar, Chapter 12: Software Quality.** Its course PDF covers quality assurance processes, reviews, dependability/integrity and early/shift-left quality activities. These changes use automated regression tests, negative cases and UI review.
- **SWEBOK Guide V4 Webinar, Chapter 9: Software Engineering Management.** Its course PDF frames planning, measuring, controlling, coordination and project risk. Track changes, owner, CI, dates and unresolved risks in Trello.
- **Course's original solved-problem fixture** `tests/e2e/sprint3/solved-problem.json`, used to independently verify accounting results.

## Release checklist

1. Review PR diff, run Backend CI, Frontend CI and read-only regression tests.
2. Merge after passing checks; verify deployment.
3. Run financial reports for correct test period and verify all accounting equations.
4. Run solved-problem SQL audit in read-only mode, review deviations and approve any data remediation separately.
5. Configure verified Resend sender, then demonstrate real successful email delivery to **two distinct actual inboxes**.
6. Capture visual screenshots of report preview, balance rules, event differences, PR links, document preview and role restrictions.
