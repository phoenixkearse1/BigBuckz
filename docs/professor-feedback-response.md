# Professor Sprint 1 & Sprint 2 feedback — response tracker

Source: `Big_Buckz_Sprint_Feedback_Template (1).pdf`, presentations on Oct 6, Oct 8, Oct 20 and Oct 22, 2026.

**Status key:** Implemented (verified in source), Proposed in feedback UI PR (not deployed until merged), Requires verification (needs a working demo or project owner decision), Outstanding (not implemented in this PR).

| Source feedback | Status | Evidence / next action |
|---|---|---|
| Trial balance as objective / feature | Requires verification | Sprint 3 source accounting checks include adjusted/post-closing trial balance; verify a user-facing trial-balance report and add to formal project objectives |
| Research SQL data sizes/types | Outstanding | Review actual schema and limits with team; preserve existing validated production data types, document agreed sizes in schema design |
| Show overlapping sprints | Documented plan | See [Gantt schedule](sprint-feedback-gantt.md); replace projected durations with verified actuals |
| Expand project assumptions | Documented plan | See Assumptions below |
| Clear All on applicable data-entry pages | In progress | Existing User, Request Account, and Account forms already reset; this PR adds unsaved-only Clear All to journal header/line inputs; audit other entry forms |
| Trello Gantt integration research | Requires verification | Trello board exists; use due/start dates and export to timeline/Gantt tool as needed; no native Gantt integration verified |
| Screenshots / steps recorder | Implemented | Sprint 3 Playwright evidence artifacts and exported test index |
| New User Click Here button | Implemented | `frontend/index.html` links to request-account |
| Downloadable filtered PDF reports | Partially implemented | Chart of Accounts report has filters and Download/Print PDF; investigate other available reports and add where absent |
| High-level and detailed Gantt | Documented plan | See linked schedule; fill actual dates from Trello activity before claiming completion |
| Fix email issue | Requires verification | Account email/user email paths exist; verify live delivery to approved test recipients; don't send unsolicited live mail |
| Picklists | Partially implemented | Category/subcategory dropdowns and email-recipient selection exist; audit remaining free-text inputs against requirements |
| Required field asterisks | Partially implemented | Key forms already have required markers; this PR adds journal-entry markers; audit all forms |
| Blue clickable items / Edit distinction | Proposed in feedback UI PR | `frontend/css/components.css` gives table and event controls blue affordances and focus states |
| Error messages from a table, not hard-coded | Outstanding | Requires backend-supported code/message catalog and consistent frontend usage; avoid replacing security messages blindly |
| Excel test evidence/screenshots | Implemented | Sprint 3 159-case test index + evidence bundle |
| Detailed Gantt vs planned / elapsed time | Documented plan | See schedule, add measured elapsed times from Trello |
| Chart of Accounts loaded in website | Implemented in code | `frontend/pages/accounts.html` fetches account list; verify expected seed accounts on hosted instance |
| Users prepared before presentation | Operational | Create/verify demo Administrator, Manager, Accountant accounts; don't store credentials in repo |
| Upload chart accounts plus account numbers | Requires verification | Accounts UI/backend present, seed list completeness not demonstrated by code alone |
| Account number to 10 digits or sprint spec | **Needs clarification** | Current account form requires 3-digit 1xx–5xx numbers and README states no fixed digit count; do NOT silently migrate production IDs until authoritative sprint specification is agreed |
| Show account detail changes in another color | Proposed in feedback UI PR | Highlight fields changed between before/after audit events |
| Friendly pop-up dialogs | Outstanding | Native confirm() used for sensitive actions; replace only with an accessible custom confirmation component and regression tests |
| Gray out unavailable manager/accountant actions | Partially implemented | Existing role-only controls hidden in several screens; CSS now makes disabled controls more visibly unavailable; must validate permission rules for every screen |
| Playwright entire test matrix / expand tests | Implemented for Sprint 3 scope | 159 tests passed in the live run; add additional cases for new UI changes |
| Trello progress and bugs | In progress | Track remaining feedback tasks and actual progress on team Trello board |

## Updated working assumptions

1. **Roles:** Administrator, Manager, and Accountant have different server-enforced permissions; hiding/greying controls never replaces API authorization.
2. **Hosting:** Render can cold-start after inactivity; browser tests should warm the service and use bounded timeouts without replaying financial writes.
3. **Database:** Shared Supabase/Render data may include records from earlier tests. Every financial write needs a unique run identifier, idempotency/reconciliation checks and explicit approval.
4. **Account numbering:** Valid numbering and length come from the approved course specification and live database constraints. Do not reshape existing numbers based solely on ambiguous presentation feedback.
5. **Evidence:** Passing Playwright tests are tied to the tested commit. UI changes in this PR need separate verification after deployment.
6. **Email:** Test email workflows only with authorized recipients and configured sender credentials.
7. **Project management:** Planned dates, estimates, elapsed time and blockers must be updated from team records; absent actuals are not assumed to be zero.
8. **Data entry:** Clear All resets only unsaved input state unless the interface explicitly warns about deleting persisted data.

## Review checklist before presentation

- Confirm account numbers and seed account list against the approved sprint document.
- Verify one valid user per role can sign in and can access only authorized actions.
- Demonstrate reports with filters and PDF export.
- Show colored Edit links, required labels, reset buttons, account audit highlighting.
- Show both schedule views and replace blank actual hours with team-recorded values.
- Run UI/browser regression checks on deployed PR commit, then attach evidence to the test index.
- Update Trello cards and note any remaining deferred requirements explicitly.
