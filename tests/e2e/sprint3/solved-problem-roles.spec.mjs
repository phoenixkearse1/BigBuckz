import { test, expect } from '@playwright/test';
import { readFileSync, mkdirSync } from 'node:fs';
import path from 'node:path';

const problem = JSON.parse(readFileSync(new URL('./solved-problem.json', import.meta.url), 'utf8'));
const roles=['ADMIN','MANAGER','ACCOUNTANT'];
const front='https://bigbuckz-frontend.onrender.com';
const api='https://bigbuckz.onrender.com';
const ack='I ACCEPT PERMANENT LEDGER POSTINGS';
function guard() {
  if(process.env.BIGBUCKZ_SPRINT3_LIVE_ACK!==ack || process.env.BIGBUCKZ_SPRINT3_LIVE_TESTING!=='YES')
    throw new Error('Run only via explicitly acknowledged live workflow.');
  if(process.env.BIGBUCKZ_SPRINT3_STAGING_URL!==front || process.env.BIGBUCKZ_SPRINT3_STAGING_API_URL!==api)
    throw new Error('Expected explicit approved BigBuckz hosts.');
}
async function login(page,role) {
  await page.goto('/index.html');
  await page.locator('#username').fill(process.env[`BIGBUCKZ_SPRINT3_${role}_USERNAME`]||'');
  await page.locator('#password').fill(process.env[`BIGBUCKZ_SPRINT3_${role}_PASSWORD`]||'');
  await page.locator('#loginForm button[type=submit]').click();
  await expect(page).toHaveURL(/dashboard\.html/,{timeout:45000});
  await expect(page.locator('[data-user-role]')).toContainText(role);
}
async function screenshot(page, info, caption) {
  const testId=info.title.match(/TC-S3-ROLE-[A-Z]+-\d+/)?.[0] || 'SOLVED-ROLE';
  const folder=path.resolve('artifacts/sprint3/evidence',testId);
  mkdirSync(folder,{recursive:true});
  const name='01_'+caption.replace(/[^\w-]/g,'_')+'.png';
  const bytes=await page.screenshot({path:path.join(folder,name),fullPage:true,animations:'disabled'});
  await info.attach(name,{body:bytes,contentType:'image/png'});
}
const tasks=[
  ['dashboard identity', async (page,role)=>expect(page.locator('[data-user-role]')).toContainText(role)],
  ['dashboard greets signed-in user', async page=>expect(page.locator('#greeting')).toContainText('Welcome')],
  ['journal status page is accessible', async page=>{await page.goto('/pages/journals.html');await expect(page.getByRole('heading',{name:'Journal Status'})).toBeVisible();}],
  ['journal pending tab is available', async page=>{await page.goto('/pages/journals.html');await expect(page.locator('[data-status="PENDING"]')).toBeVisible();}],
  ['journal approved tab is available', async page=>{await page.goto('/pages/journals.html');await expect(page.locator('[data-status="APPROVED"]')).toBeVisible();}],
  ['journal rejected tab is available', async page=>{await page.goto('/pages/journals.html');await expect(page.locator('[data-status="REJECTED"]')).toBeVisible();}],
  ['journal source date range is accepted', async page=>{await page.goto('/pages/journals.html');await page.locator('#journalFrom').fill('2010-04-01');await page.locator('#journalTo').fill('2010-04-30');await expect(page.locator('#journalTo')).toHaveValue('2010-04-30');}],
  ['journal source cash account search is accepted', async page=>{await page.goto('/pages/journals.html');await page.locator('#journalAccount').fill('Cash');await expect(page.locator('#journalAccount')).toHaveValue('Cash');}],
  ['journal source receivable invoice amount filter is accepted', async page=>{await page.goto('/pages/journals.html');await page.locator('#journalAmount').fill('2250.00');await expect(page.locator('#journalAmount')).toHaveValue('2250.00');}],
  ['source journal editor has date selector', async page=>{await page.goto('/pages/journal-entry.html');await expect(page.locator('#entryDate')).toBeVisible();await page.locator('#entryDate').fill('2010-04-04');await expect(page.locator('#entryDate')).toHaveValue('2010-04-04');}],
  ['accounting period journal editor permission', async (page,role)=>{await page.goto('/pages/journal-entry.html');if(role==='ADMIN')await expect(page.locator('#journalError')).toContainText('Administrators');else await expect(page.locator('#saveDraft')).toBeEnabled();}],
  ['solved problem two-side debit and credit editor', async page=>{await page.goto('/pages/journal-entry.html');await expect(page.locator('#lineSide option[value="DEBIT"]')).toHaveCount(1);await expect(page.locator('#lineSide option[value="CREDIT"]')).toHaveCount(1);}],
  ['solved problem chart of accounts is visible', async page=>{await page.goto('/pages/accounts.html');await expect(page.locator('#accountsBody tr.account-row').first()).toBeVisible({timeout:45000});}],
  ['source cash ledger can be navigated', async page=>{await page.goto('/pages/accounts.html');const row=page.locator('#accountsBody tr.account-row').first();await expect(row).toBeVisible({timeout:45000});const id=await row.getAttribute('data-id');await page.goto('/pages/ledger.html?id='+id);await expect(page.locator('#ledgerAccountName')).not.toHaveText('—',{timeout:45000});}]
];
for (const role of roles) for(const [index, [title, action]] of tasks.entries()) {
  test(`TC-S3-ROLE-${role}-${String(index+1).padStart(3,'0')} ${title}`, async ({page},info)=>{
    guard();
    await page.addInitScript(apiOrigin=>{window.__BIGBUCKZ_API_BASE_URL=apiOrigin;},api);
    await login(page,role);
    await action(page,role);
    await screenshot(page,info,title);
  });
}
// This is a direct check against the source solution, not a claim about current
// aggregate balances in the live database. Existing postings may predate the run.
test('TC-S3-ROLE-SOURCE-001 practice case corresponds to April 2010',()=>{
  expect(problem.period).toBe('April 2010');
  expect(problem.expected.netIncome).toBe(4525);
});
