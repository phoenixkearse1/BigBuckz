# BigBuckz — high-level and task-level schedule

This is a **planning view**, not a historical time record. Due dates for Sprint 1 (Oct 6) and Sprint 2 (Oct 20) are from the professor's feedback PDF. Sprint 3 acceptance evidence was generated Nov 3. Overlaps below show dependencies and concurrent work, not a claim that every task was completed on a particular day.

## High-level Gantt / sprint overlap

| Workstream | Sep 28–Oct 4 | Oct 5–11 | Oct 12–18 | Oct 19–25 | Oct 26–Nov 1 | Nov 2–8 |
|---|:---:|:---:|:---:|:---:|:---:|:---:|
| Sprint 1: user/admin/auth and initial integration | ■ | ■ | | | | |
| Sprint 2: Chart of Accounts / backend validation | | ■ | ■ | ■ | | |
| Sprint 3: journalizing and role/browser acceptance | | | ■ | ■ | ■ | ■ |
| Testing, evidence and professor feedback changes | | ■ | ■ | ■ | ■ | ■ |

**Milestones:** Sprint 1 professor presentation Oct 6; Sprint 2 professor presentation Oct 20 and follow-up Oct 22; Sprint 3 live acceptance run Nov 3.

## Detailed task plan and effort tracker

*Hours are intentionally blank until team records or time logs confirm them. Target dates are proposed review targets, not historical actuals.*

| Task | Owner / team | Planned window | Estimate (h) | Actual (h) | Evidence / dependency |
|---|---|---|---|---|---|
| Authentication / account recovery | Shared team | Sprint 1 | TBD | TBD | Sprint 1 demo evidence |
| Chart of Accounts UI/API integration | Frontend / backend | Sprint 2 | TBD | TBD | Sprint 2 browser evidence |
| Validate account-number requirement | Team lead + professor | Next review | TBD | TBD | Approved sprint requirements |
| Trial balance as report / objective | Frontend / backend | Next sprint | TBD | TBD | Requirement + user-facing demo |
| Journalizing and manager review | Shared team | Sprint 3 | TBD | TBD | 159-case test evidence |
| Risk-free feedback UI adjustments | Frontend | Nov 3 onward | TBD | TBD | Feedback PR |
| Centralize error code/messages | Backend / frontend | Next sprint | TBD | TBD | DB/catalog design and security review |
| Report download / filters audit | Frontend | Next sprint | TBD | TBD | Screenshots + test cases |
| Email delivery end-to-end validation | Backend | Next sprint | TBD | TBD | Authorized test inbox |
| Trello history / actual-time reconciliation | Team lead | Before next presentation | TBD | TBD | Board cards and activity |
| Accessible confirmation dialogs | Frontend | Next sprint | TBD | TBD | Keyboard accessibility tests |
| Professor feedback retest | QA | After UI changes merge | TBD | TBD | Acceptance checklist |

### How to maintain this with Trello

1. Use the BigBuckz Trello board's card start/due dates to represent planned windows.
2. Record actual time on cards or in this table; do not infer it from status.
3. Export dates and time estimates to a Gantt-capable tool if the professor needs task-level bars.
4. Update the high-level grid when dependencies shift; overlapping tasks are expected.
5. Attach the final Gantt screenshot/export to the Sprint evidence package.

See [feedback implementation tracker](professor-feedback-response.md).
