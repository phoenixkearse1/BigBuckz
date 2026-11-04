# Sprint 3 demo quick check — Nov 3, 2026, 7:20 PM Eastern

## Live presentation order (avoid new financial writes)
1. Open the hosted app early to let Render wake up. Sign in with existing demo accounts.
2. Administrator: Chart of Accounts. Show the visible account number, category, and status; search by number and open Account Details → Ledger.
3. Explain current account numbering: **ten digits**, first digit = category (1 Asset, 2 Liability, 3 Equity, 4 Revenue, 5 Expense). The professor said **ten digits OR the sprint-document format**. This is the **implemented** format, not a new professor-approved ten-digit change.
4. Demonstrate account report filters and **Download / Print PDF**. Test browser PDF print dialog before presenting.
5. Show audit history with changed values highlighted, blue Edit links, required-field markers and Clear All on unsaved inputs.
6. Sign in as Manager and Accountant. Show permitted pages/links. Confirm admin-only controls cannot perform unauthorized writes. Do not alter users or financial records just for the presentation.
7. Demonstrate Journal Status and Ledger via existing approved entries. Reuse the **successful recorded video** and screenshots for the full 28-journal accounting cycle instead of posting them again.
8. Open GitHub Actions run #41720007944 to show the completed 159-case result and evidence archive. Do **not** click Re-run.
9. Open the detailed Gantt file and Trello feedback checklist. Point out remaining work explicitly.

## Before start
- [ ] Render frontend and backend respond
- [ ] Demo users for all three roles sign in
- [ ] Required Chart of Accounts entries have correct names, numbers and categories
- [ ] Account Details → Ledger navigation works
- [ ] Existing approved journals and balances match the evidence bundle
- [ ] Accounts report filter and Print/PDF view work
- [ ] Gantt and saved video open locally
- [ ] No public display of passwords, browser secrets or private user records

## Unresolved / do not improvise at demo
- The current implementation deliberately requires ten-digit account numbers, but source project docs say final length was not confirmed. Do not claim this fulfills a ten-digit requirement without the professor's approval.
- Expanding numbers requires backend validation, existing data migration and updated tests; do **not** change them immediately before a live graded demo.
- Email delivery, database-backed error message catalog, full role action audit and optional modal improvements have not been verified as complete.
- Sprint 2 50+ screenshot evidence is separate outstanding work.

### Confirmed professor decision (Nov 3)
Professor requires exactly **ten digits**. Production must be migrated and updated code deployed together; do not describe un-migrated three-digit accounts as compliant. See [migration plan](ten-digit-account-number-migration.md).
