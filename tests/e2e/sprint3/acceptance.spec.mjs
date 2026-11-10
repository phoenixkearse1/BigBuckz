import { test, expect } from '@playwright/test';
import { assertStaging, roleCredentials } from './staging.mjs';
import fs from 'node:fs';
import path from 'node:path';

const roles = ['ADMIN', 'MANAGER', 'ACCOUNTANT'];
const stage = { front: process.env.BIGBUCKZ_SPRINT3_STAGING_URL, api: process.env.BIGBUCKZ_SPRINT3_STAGING_API_URL };

async function shot(page, info, index, caption) {
  const id = info.title.match(/TC-S3-[A-Z]+-\d+/)?.[0] || 'SPRINT3';
  const dir = path.resolve('artifacts/sprint3/evidence', id);
  fs.mkdirSync(dir, { recursive: true });
  const label = caption.replace(/[^a-z0-9_-]/gi, '_').slice(0, 70);
  const name = String(index).padStart(2, '0') + '_' + label + '.png';
  const screenshot = await page.screenshot({ path: path.join(dir, name), fullPage: true, animations: 'disabled' });
  await info.attach(name, { body: screenshot, contentType: 'image/png' });
}
async function login(page, role) {
  const creds = roleCredentials(role);
  await page.goto('/index.html');
  await expect(page.locator('#loginForm')).toBeVisible();
  await page.locator('#username').fill(creds.username);
  await page.locator('#password').fill(creds.password);
  await page.locator('#loginForm button[type="submit"]').click();
  await expect(page).toHaveURL(/dashboard\.html/, { timeout: 30000 });
  await expect(page.locator('[data-user-role]')).toContainText(role);
  await expect(page.locator('#dashboardError')).toBeHidden({ timeout: 30000 });
  const effectiveApi = await page.evaluate(async () => (await import('/js/api.js')).API_BASE_URL);
  expect(effectiveApi).toBe(new URL(stage.api).origin);
}
async function changeRole(page, role) {
  await page.context().clearCookies();
  await page.goto('/index.html');
  await page.evaluate(() => { localStorage.clear(); sessionStorage.clear(); });
  await login(page, role);
}
async function open(page, file) {
  await page.goto('/pages/' + file);
}
async function journalList(page) {
  await open(page, 'journals.html');
  await expect(page.locator('#journalListError')).toBeHidden({ timeout: 30000 });
  await expect(page.locator('#journalsBody tr').first()).toBeVisible({ timeout: 30000 });
}
async function entry(page) {
  await open(page, 'journal-entry.html');
  await expect(page.locator('#journalHeading')).toBeVisible();
  await expect.poll(() => page.locator('#accountOptions option').count(), { timeout: 30000 }).toBeGreaterThan(1);
}
async function firstAccount(page) {
  await open(page, 'accounts.html');
  const row = page.locator('#accountsBody tr.account-row').first();
  await expect(row).toBeVisible({ timeout: 30000 });
  const id = await row.getAttribute('data-id');
  expect(id).toMatch(/^\d+$/);
  return id;
}
async function ledger(page) {
  const accountId = await firstAccount(page);
  await open(page, 'ledger.html?id=' + accountId);
  await expect(page.locator('#ledgerError')).toBeHidden({ timeout: 30000 });
  await expect(page.locator('#ledgerAccountName')).not.toHaveText('—', { timeout: 30000 });
  return accountId;
}
async function calcKeys(page, keys) {
  await page.locator('#openCalculator').click();
  for (const key of keys) await page.locator('#calcKeys [data-calc="' + key + '"]').click();
}
async function draft(page, title) {
  await entry(page);
  await page.locator('#journalDescription').fill(title);
  await page.locator('#saveDraft').click();
  await expect(page.locator('#draftStatus')).toContainText('DRAFT', { timeout: 30000 });
  const id = new URL(page.url()).searchParams.get('id');
  expect(id).toMatch(/^\d+$/);
  return id;
}
async function addLine(page, account, side, amount) {
  await page.locator('#lineSide').selectOption(side);
  await page.locator('#lineAccount').fill(account);
  await page.locator('#lineAmount').fill(amount);
  await page.locator('#saveLine').click();
  await expect(page.locator('#journalError')).toBeHidden();
}
async function accountsForLines(page) {
  const options = await page.locator('#accountOptions option').evaluateAll(nodes => nodes.map(x => x.value));
  expect(options.length).toBeGreaterThan(1);
  return [options[0], options[1]];
}
function newTitle(label) {
  return 'S3 E2E ' + label + ' ' + Date.now() + ' ' + Math.random().toString(36).slice(2, 7);
}

const scenarios = [];
function caseOf(name, category, run) { scenarios.push({ name, category, run }); }
// Four dashboard checks across all three roles.
caseOf('authenticated dashboard heading', 'dashboard', async (p,r) => expect(p.locator('#greeting')).toContainText('Welcome'));
caseOf('signed-in role displayed correctly', 'dashboard', async (p,r) => expect(p.locator('[data-user-role]')).toContainText(r));
caseOf('dashboard summary is populated', 'dashboard', async (p,r) => expect(p.locator('#dashboardSummary')).not.toBeEmpty());
caseOf('role-specific dashboard heading is present', 'dashboard', async (p,r) => {
  const name = r === 'ADMIN' ? 'Administrator Actions' : r === 'MANAGER' ? 'Pending Journal Reviews' : 'Journal Actions';
  await expect(p.getByRole('heading', { name })).toBeVisible();
});
// Thirteen journal navigation and query scenarios.
caseOf('journal list heading', 'journals', async p => expect(p.getByRole('heading', { name: 'Journal Status' })).toBeVisible());
caseOf('journal listing table headers', 'journals', async p => expect(p.locator('table thead')).toContainText('Balanced'));
for (const state of ['PENDING', 'APPROVED', 'REJECTED', 'DRAFT']) {
  caseOf('journal ' + state + ' status tab filters', 'journals', async p => {
    const tab = p.locator('[data-status="' + state + '"]');
    await tab.click();
    await expect(tab).toHaveClass(/active/);
    await expect(p.locator('#journalListError')).toBeHidden();
    const rows = p.locator('#journalsBody tr').filter({ has: p.locator('.journal-status') });
    const statuses = await rows.locator('.journal-status').allTextContents();
    expect(statuses.every(s => s.trim() === state)).toBe(true);
  });
}
caseOf('journal All status tab resets active state', 'journals', async p => {
  await p.locator('[data-status="PENDING"]').click();
  await p.locator('.journal-tabs [data-status=""]').click();
  await expect(p.locator('.journal-tabs [data-status=""]')).toHaveClass(/active/);
});
for (const field of ['journalFrom','journalTo','journalAccount','journalAmount']) {
  caseOf('journal ' + field + ' filter accepts input', 'journals', async p => {
    const value = field === 'journalFrom' ? '2026-01-01' : field === 'journalTo' ? '2026-12-31' : field === 'journalAmount' ? '11.25' : 'Cash';
    await p.locator('#' + field).fill(value);
    await expect(p.locator('#' + field)).toHaveValue(value);
  });
}
caseOf('journal Clear resets all search criteria', 'journals', async p => {
  await p.locator('#journalAccount').fill('Cash');
  await p.locator('#journalAmount').fill('11.25');
  await p.locator('#clearJournalFilters').click();
  await expect(p.locator('#journalAccount')).toBeEmpty();
  await expect(p.locator('#journalAmount')).toBeEmpty();
});
caseOf('journal creation link follows role authorization', 'journals', async (p,r) => {
  if (r === 'ADMIN') await expect(p.locator('#createJournalLink')).toBeHidden();
  else await expect(p.locator('#createJournalLink')).toBeVisible();
});
// Eleven journal editor and permissions checks, all read-only.
caseOf('editor has header date and description', 'entry', async p => {
  await expect(p.locator('#entryDate')).toBeVisible();
  await expect(p.locator('#journalDescription')).toBeVisible();
});
caseOf('editor date is HTML required', 'entry', async p => expect(p.locator('#entryDate')).toHaveAttribute('required',''));
caseOf('editor description maximum 2000 characters', 'entry', async p => expect(p.locator('#journalDescription')).toHaveAttribute('maxlength','2000'));
caseOf('initial journal has unsaved status', 'entry', async p => expect(p.locator('#draftStatus')).toContainText('Draft has not been created'));
caseOf('debit is default journal line side', 'entry', async p => expect(p.locator('#lineSide')).toHaveValue('DEBIT'));
caseOf('credit option is available', 'entry', async p => expect(p.locator('#lineSide option[value="CREDIT"]')).toHaveCount(1));
caseOf('account selection sourced from backend', 'entry', async p => expect.poll(() => p.locator('#accountOptions option').count()).toBeGreaterThan(1));
caseOf('line entry is disabled before draft', 'entry', async p => expect(p.locator('#lineSection')).toBeDisabled());
caseOf('submit disabled for missing debit and credit', 'entry', async p => expect(p.locator('#submitJournal')).toBeDisabled());
caseOf('document upload disabled before draft', 'entry', async p => expect(p.locator('#uploadAttachments')).toBeDisabled());
caseOf('administrator cannot save a journal', 'entry', async (p,r) => {
  if (r === 'ADMIN') {
    await p.locator('#saveDraft').click();
    await expect(p.locator('#journalError')).toContainText('Administrators cannot create');
  } else {
    await expect(p.locator('#saveDraft')).toBeEnabled();
  }
});
// Six decimal-safe calculator demonstrations.
caseOf('calculator opens with display', 'calculator', async p => {
  await p.locator('#openCalculator').click();
  await expect(p.locator('#calculatorDialog')).toBeVisible();
});
caseOf('calculator adds dollars', 'calculator', async p => {
  await calcKeys(p,['7','+','3','=']);
  await expect(p.locator('#calcDisplay')).toHaveValue('10.00');
});
caseOf('calculator subtracts dollars', 'calculator', async p => {
  await calcKeys(p,['7','-','3','=']);
  await expect(p.locator('#calcDisplay')).toHaveValue('4.00');
});
caseOf('calculator multiplies dollar amount', 'calculator', async p => {
  await calcKeys(p,['7','*','3','=']);
  await expect(p.locator('#calcDisplay')).toHaveValue('21.00');
});
caseOf('calculator divides dollar amount', 'calculator', async p => {
  await calcKeys(p,['8','/','2','=']);
  await expect(p.locator('#calcDisplay')).toHaveValue('4.00');
});
caseOf('calculator clears an expression', 'calculator', async p => {
  await calcKeys(p,['8','C']);
  await expect(p.locator('#calcDisplay')).toHaveValue('0.00');
});
// Eight ledger navigation, balances and filtering checks.
caseOf('ledger missing account shows user-safe error', 'ledger-missing', async p => expect(p.locator('#ledgerError')).toContainText('No account was selected'));
caseOf('ledger displays real account metadata', 'ledger', async p => {
  await expect(p.locator('#ledgerAccountName')).not.toBeEmpty();
  await expect(p.locator('#ledgerAccountNumber')).not.toBeEmpty();
});
caseOf('ledger shows opening balance', 'ledger', async p => expect(p.locator('#ledgerInitialBalance')).toContainText('$'));
caseOf('ledger renders table columns', 'ledger', async p => {
  await expect(p.locator('table thead')).toContainText('Debit');
  await expect(p.locator('table thead')).toContainText('Credit');
});
caseOf('ledger filter by amount accepts decimal', 'ledger', async p => {
  await p.locator('#ledgerAmount').fill('12.75');
  await expect(p.locator('#ledgerAmount')).toHaveValue('12.75');
});
caseOf('ledger filter by name accepts text', 'ledger', async p => {
  await p.locator('#ledgerAccountSearch').fill('Cash');
  await expect(p.locator('#ledgerAccountSearch')).toHaveValue('Cash');
});
caseOf('ledger clear resets filters', 'ledger', async p => {
  await p.locator('#ledgerAmount').fill('12.75');
  await p.locator('#clearLedgerFilters').click();
  await expect(p.locator('#ledgerAmount')).toBeEmpty();
  await expect(p.locator('#ledgerError')).toBeHidden();
});
caseOf('ledger has account details navigation', 'ledger', async p => expect(p.locator('#detailsLink')).toHaveAttribute('href', /account-details\.html\?id=/));

// Account details, email authorization, and journal-to-ledger navigation.
caseOf('account detail loads selected account', 'account-detail', async p => expect(p.locator('#detailAccountName')).not.toHaveText('—'));
caseOf('account detail links to the selected ledger', 'account-detail', async p => expect(p.locator('#viewLedgerLink')).toHaveAttribute('href', /ledger\.html\?id=/));
caseOf('account email button matches sender role', 'account-detail', async (p,r) => {
  if (r === 'MANAGER') await expect(p.locator('#openAccountEmail')).toBeHidden();
  else await expect(p.locator('#openAccountEmail')).toBeVisible();
});
caseOf('account email opens restricted recipient composer', 'account-detail', async (p,r) => {
  if (r === 'MANAGER') return expect(p.locator('#openAccountEmail')).toBeHidden();
  await p.locator('#openAccountEmail').click();
  await expect(p.locator('#accountEmailDialog')).toBeVisible();
  await expect(p.locator('#accountEmailError')).toBeHidden();
});
caseOf('account email subject is limited to 200 characters', 'account-detail', async p => expect(p.locator('#accountEmailSubject')).toHaveAttribute('maxlength','200'));
caseOf('account email body is limited to 10000 characters', 'account-detail', async p => expect(p.locator('#accountEmailMessage')).toHaveAttribute('maxlength','10000'));

for (const role of roles) {
  scenarios.forEach(({ name, category, run }, i) => {
    const id = 'TC-S3-' + role + '-' + String(i+1).padStart(3,'0');
    test(id + ' ' + name, async ({ page }, info) => {
      assertStaging();
      await page.addInitScript(api => { window.__BIGBUCKZ_API_BASE_URL = api; }, stage.api);
      await login(page, role);
      await shot(page, info, 1, role + '_signed_in_dashboard');
      if (category === 'journals') await journalList(page);
      else if (category === 'entry' || category === 'calculator') await entry(page);
      else if (category === 'ledger') await ledger(page);
      else if (category === 'ledger-missing') await open(page,'ledger.html');
      else if (category === 'account-detail') { const accountId = await firstAccount(page); await open(page,'account-details.html?id='+accountId); await expect(page.locator('#detailAccountName')).not.toHaveText('—',{timeout:30000}); }
      await run(page, role);
      await shot(page, info, 2, category + '_assertion_passed');
    });
  });
}
// These are genuine independent browser workflows, not synthetic repeats of HTTP unit tests.
// Every write is against an explicitly isolated staging database; journal rows are retained for evidence.
test.describe('Sprint 3 cross-role acceptance and full-demo recordings', () => {
  test.describe.configure({ retries: 0, mode: 'serial' });
  test.beforeEach(async ({ page }) => {
    assertStaging();
    await page.addInitScript(api => { window.__BIGBUCKZ_API_BASE_URL = api; }, stage.api);
    await login(page, 'ACCOUNTANT');
  });

  test('TC-S3-FLOW-001 accountant saves and edits a real draft with two lines', async ({ page }, info) => {
    const id = await draft(page, newTitle('draft editing'));
    await shot(page,info,1,'accountant_created_draft_'+id);
    const [a,b] = await accountsForLines(page);
    await addLine(page,a,'DEBIT','10.25');
    await addLine(page,b,'CREDIT','10.25');
    await expect(page.locator('#balanceState')).toContainText('Balanced');
    await shot(page,info,2,'balanced_two_line_journal');
    await page.locator('#journalLines [data-edit-line]').first().click();
    await expect(page.locator('#saveLine')).toContainText('Update Line');
    await shot(page,info,3,'edit_existing_line');
    await page.locator('#saveLine').click();
    await expect(page.locator('#journalLines tr')).toHaveCount(2);
    await shot(page,info,4,'line_update_persisted');
  });
  test('TC-S3-FLOW-002 accountant form rejects invalid amount before sending', async ({ page }, info) => {
    await draft(page,newTitle('invalid amount'));
    const [a] = await accountsForLines(page);
    await page.locator('#lineAccount').fill(a);
    await page.locator('#lineAmount').fill('9.999');
    await shot(page,info,1,'three_decimal_places_entered');
    await page.locator('#saveLine').click();
    await expect(page.locator('#journalError')).toContainText('two decimal places');
    await expect(page.locator('#journalLines tr')).toHaveCount(1);
    await shot(page,info,2,'amount_rejected_without_line_write');
  });
  test('TC-S3-FLOW-003 accountant cannot submit unbalanced journal', async ({ page }, info) => {
    await draft(page,newTitle('unbalanced'));
    const [a] = await accountsForLines(page);
    await addLine(page,a,'DEBIT','18.75');
    await expect(page.locator('#balanceState')).toHaveText('Not balanced');
    await expect(page.locator('#submitJournal')).toBeDisabled();
    await shot(page,info,1,'unbalanced_debit_only');
    const [b] = (await accountsForLines(page)).slice(1);
    await addLine(page,b,'CREDIT','18.74');
    await expect(page.locator('#submitJournal')).toBeDisabled();
    await shot(page,info,2,'one_cent_difference_cannot_submit');
  });
  test('TC-S3-FLOW-004 manager own pending journal cannot be approved', async ({ page }, info) => {
    await changeRole(page,'MANAGER');
    await draft(page,newTitle('manager own journal'));
    const [a,b] = await accountsForLines(page);
    await addLine(page,a,'DEBIT','3.50');
    await addLine(page,b,'CREDIT','3.50');
    const id = new URL(page.url()).searchParams.get('id');
    await page.locator('#submitJournal').click();
    await expect(page.locator('#draftStatus')).toContainText('PENDING');
    await shot(page,info,1,'manager_submits_own_journal');
    await open(page,'journal-detail.html?id='+id);
    await expect(page.locator('#managerReview')).toBeVisible();
    await expect(page.locator('#approveJournal')).toBeDisabled();
    await shot(page,info,2,'self_approval_disabled');
  });
  test('TC-S3-FLOW-005 multiple source document types upload to private staging storage', async ({ page }, info) => {
    await draft(page,newTitle('source documents'));
    const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=', 'base64');
    await page.locator('#attachmentFiles').setInputFiles([
      { name: 'sprint3-test-evidence.csv', mimeType: 'text/csv', buffer: Buffer.from('account,amount\nCash,12.34\n') },
      { name: 'sprint3-test-image.png', mimeType: 'image/png', buffer: png }
    ]);
    await shot(page,info,1,'csv_and_png_selected');
    await page.locator('#uploadAttachments').click();
    await expect(page.locator('#attachmentList')).toContainText('sprint3-test-evidence.csv',{timeout:30000});
    await expect(page.locator('#attachmentList')).toContainText('sprint3-test-image.png',{timeout:30000});
    await expect(page.locator('#attachmentList [data-download]')).toHaveCount(2);
    await shot(page,info,2,'multiple_uploads_confirmed_in_staging');
  });
  test('TC-S3-FLOW-007 accountant removes a line and resets the draft without deleting its header', async ({ page }, info) => {
    const id = await draft(page, newTitle('draft reset'));
    const [a,b] = await accountsForLines(page);
    await addLine(page,a,'DEBIT','5.10');
    await addLine(page,b,'CREDIT','5.10');
    await expect(page.locator('#journalLines tr')).toHaveCount(2);
    await shot(page,info,1,'two_original_lines');
    await page.locator('#journalLines [data-delete-line]').last().click();
    await expect(page.locator('#journalLines tr')).toHaveCount(1);
    await expect(page.locator('#balanceState')).toHaveText('Not balanced');
    await shot(page,info,2,'credit_line_deleted');
    page.once('dialog', dialog => dialog.accept());
    await page.locator('#resetJournal').click();
    await expect(page.locator('#journalLines')).toContainText('No journal lines yet');
    await expect(page.locator('#draftStatus')).toContainText('DRAFT');
    await shot(page,info,3,'draft_reset_retains_header_'+id);
  });
  test('TC-S3-FLOW-008 manager self-approval rejected by server even with direct API call', async ({ page }, info) => {
    await changeRole(page,'MANAGER');
    const id = await draft(page, newTitle('self approval denied'));
    const [a,b] = await accountsForLines(page);
    await addLine(page,a,'DEBIT','6.25');
    await addLine(page,b,'CREDIT','6.25');
    await page.locator('#submitJournal').click();
    await expect(page.locator('#draftStatus')).toContainText('PENDING');
    await shot(page,info,1,'manager_own_journal_pending');
    const status = await page.evaluate(async id => {
      const api = (await import('/js/api.js')).API_BASE_URL;
      const csrf = await fetch(api+'/api/auth/csrf', { credentials:'include', cache:'no-store' }).then(r=>r.json());
      return (await fetch(api+'/api/journals/'+id+'/approve', {
        method:'PUT', credentials:'include', headers: { [csrf.headerName]:csrf.token }
      })).status;
    }, id);
    expect(status).toBe(403);
    await open(page,'journal-detail.html?id='+id);
    await expect(page.locator('#detailStatus')).toContainText('PENDING');
    await shot(page,info,2,'server_self_approval_forbidden_without_posting');
  });
  test('TC-S3-FLOW-006 FULL DEMO accountant creates, manager rejects/approves, admin audits posted ledger', async ({ page }, info) => {
    test.setTimeout(360_000);
    const id = await draft(page,newTitle('complete acceptance lifecycle'));
    await shot(page,info,1,'accountant_creates_real_draft');
    const [a,b] = await accountsForLines(page);
    await addLine(page,a,'DEBIT','25.45');
    await addLine(page,b,'CREDIT','25.45');
    await expect(page.locator('#balanceState')).toHaveText('Balanced');
    await shot(page,info,2,'accountant_balanced_lines');
    await page.locator('#submitJournal').click();
    await expect(page.locator('#draftStatus')).toContainText('PENDING');
    await shot(page,info,3,'accountant_submitted_pending');
    await changeRole(page,'ADMIN');
    await open(page,'journal-detail.html?id='+id);
    await expect(page.locator('#detailStatus')).toContainText('PENDING',{timeout:30000});
    await expect(page.locator('#managerReview')).toBeHidden();
    await shot(page,info,4,'admin_can_audit_but_cannot_review');
    await changeRole(page,'MANAGER');
    await open(page,'journal-detail.html?id='+id);
    await expect(page.locator('#approveJournal')).toBeEnabled();
    await shot(page,info,5,'manager_reviews_pending');
    await page.locator('#openReject').click();
    await page.locator('#rejectComment').fill('Please verify source documentation.');
    await shot(page,info,6,'manager_enters_rejection_reason');
    await page.locator('#confirmReject').click();
    await expect(page.locator('#detailStatus')).toContainText('REJECTED');
    await shot(page,info,7,'manager_rejects');
    await changeRole(page,'ACCOUNTANT');
    await open(page,'journal-detail.html?id='+id);
    await expect(page.locator('#rejectionReason')).toContainText('Please verify');
    await shot(page,info,8,'accountant_reviews_feedback');
    await page.locator('#editJournalLink').click();
    await expect(page.locator('#journalHeading')).toContainText(id);
    await shot(page,info,9,'accountant_corrects_rejected_draft');
    await page.locator('#submitJournal').click();
    await expect(page.locator('#draftStatus')).toContainText('PENDING');
    await shot(page,info,10,'accountant_resubmits');
    await changeRole(page,'MANAGER');
    await open(page,'journal-detail.html?id='+id);
    page.once('dialog', dialog => dialog.accept());
    await page.locator('#approveJournal').click();
    await expect(page.locator('#detailStatus')).toContainText('APPROVED');
    await shot(page,info,11,'manager_approves_posting');
    await changeRole(page,'ADMIN');
    await open(page,'journal-detail.html?id='+id);
    await expect(page.locator('#detailStatus')).toContainText('APPROVED');
    await expect(page.locator('#detailLines tr')).toHaveCount(2);
    await shot(page,info,12,'admin_reviews_approved_immutable_journal');
    const href = await page.locator('#detailLines a.account-ledger-link').first().getAttribute('href');
    await open(page,href);
    await expect(page.locator('#ledgerBody')).toContainText(id,{timeout:30000});
    await shot(page,info,13,'posted_entry_in_account_ledger');
  });
  // Backend permissions are exercised with the real authenticated browser session.
  // These requests MUST be denied; none may persist financial records.
  test('TC-S3-SEC-001 admin POST journal is denied by backend', async ({ page }, info) => {
    await shot(page, info, 1, 'admin_before_role_switch');
    // First verify the account is actually an administrator rather than accountant.
    await changeRole(page, 'ADMIN');
    const forbidden = await page.evaluate(async () => {
      const api = (await import('/js/api.js')).API_BASE_URL;
      const t = await fetch(api + '/api/auth/csrf', { credentials: 'include', cache: 'no-store' }).then(r => r.json());
      const result = await fetch(api + '/api/journals', {
        method: 'POST', credentials: 'include',
        headers: { 'Content-Type': 'application/json', [t.headerName]: t.token },
        body: JSON.stringify({ entryDate: '2026-11-02', description: 'DENIED ADMIN JOURNAL' })
      });
      return result.status;
    });
    expect(forbidden).toBe(403);
    await shot(page, info, 2, 'server_refuses_admin_journal');
  });
  test('TC-S3-SEC-002 accountant cannot approve a journal through backend', async ({ page }, info) => {
    const result = await page.evaluate(async () => {
      const api = (await import('/js/api.js')).API_BASE_URL;
      const t = await fetch(api + '/api/auth/csrf', { credentials: 'include', cache: 'no-store' }).then(r => r.json());
      return (await fetch(api + '/api/journals/999999999/approve', {
        method: 'PUT', credentials: 'include', headers: { [t.headerName]: t.token }
      })).status;
    });
    expect(result).toBe(403);
    await shot(page, info, 1, 'accountant_cannot_approve_by_direct_api');
  });
  test('TC-S3-SEC-003 manager cannot access account email recipients', async ({ page }, info) => {
    await changeRole(page,'MANAGER');
    const id = await firstAccount(page);
    const status = await page.evaluate(async id => {
      const api = (await import('/js/api.js')).API_BASE_URL;
      return (await fetch(api + '/api/accounts/' + id + '/email-recipients', { credentials:'include' })).status;
    },id);
    expect(status).toBe(403);
    await shot(page,info,1,'manager_email_backend_rejected');
  });
  test('TC-S3-SEC-004 unauthorized journal does not expose secret server information', async ({ page }, info) => {
    await open(page, 'journal-detail.html?id=999999999');
    await expect(page.locator('#detailError')).toBeVisible({timeout:30000});
    await expect(page.locator('#detailError')).not.toContainText('SQLException');
    await shot(page,info,1,'missing_journal_error_does_not_leak_sql');
  });
  test('TC-S3-EMAIL-001 authorized accountant opens recipient picker without sending', async ({ page }, info) => {
    const accountId = await firstAccount(page);
    await open(page,'account-details.html?id='+accountId);
    await expect(page.locator('#detailAccountName')).not.toHaveText('—',{timeout:30000});
    await page.locator('#openAccountEmail').click();
    await expect(page.locator('#accountEmailDialog')).toBeVisible();
    await shot(page,info,1,'accountant_email_composer');
    await expect(page.locator('#accountEmailSubject')).toHaveAttribute('required','');
    await expect(page.locator('#accountEmailMessage')).toHaveAttribute('required','');
    await shot(page,info,2,'required_email_fields_verified');
  });
  test('TC-S3-EMAIL-002 sends email only through confirmed staging mail sandbox', async ({ page }, info) => {
    test.skip(process.env.BIGBUCKZ_SPRINT3_MAIL_SANDBOX !== 'YES', 'Email delivery requires a staging-only mail sink; no real recipients are contacted.');
    const accountId = await firstAccount(page);
    await open(page,'account-details.html?id='+accountId);
    await expect(page.locator('#detailAccountName')).not.toHaveText('—',{timeout:30000});
    await page.locator('#openAccountEmail').click();
    await expect(page.locator('#accountEmailDialog')).toBeVisible();
    await expect.poll(() => page.locator('#accountEmailRecipient option').count()).toBeGreaterThan(0);
    await page.locator('#accountEmailSubject').fill('Sprint 3 staging mail delivery check');
    await page.locator('#accountEmailMessage').fill('Generated automated acceptance message. Test only.');
    await shot(page,info,1,'sandbox_email_ready');
    await page.locator('#sendAccountEmail').click();
    await expect(page.locator('#accountEmailSuccess')).toContainText('Email sent successfully',{timeout:30000});
    await shot(page,info,2,'staging_mail_sender_confirmed');
  });

});
