import { test, expect } from '@playwright/test';
import fs from 'node:fs';
import path from 'node:path';
import { signIn } from '../helpers/evidence.mjs';

/**
 * Safe browser acceptance suite. No POST/PUT/PATCH/DELETE calls are made by this suite.
 * Do not substitute UI render assertions for the gated accounting-posting tests.
 * Each test independently signs in and saves a screenshot AFTER a real assertion.
 */
const roles = ['ADMIN', 'MANAGER', 'ACCOUNTANT'];
const frontend = process.env.BIGBUCKZ_SPRINT4_FRONTEND_URL;
const api = process.env.BIGBUCKZ_SPRINT4_API_URL;
let serial = 0;

function allowRun() {
  if (process.env.BIGBUCKZ_SPRINT4_READONLY_CONFIRM !== 'YES')
    throw new Error('Explicit BIGBUCKZ_SPRINT4_READONLY_CONFIRM=YES required.');
  if (!frontend || !api || !/^https?:\/\//.test(frontend) || !/^https?:\/\//.test(api))
    throw new Error('Set explicit Sprint 4 frontend and API origins.');
  if (new URL(frontend).origin === new URL(api).origin)
    throw new Error('Supply distinct frontend and backend API origins.');
}
function credentials(role) {
  const username = process.env['BIGBUCKZ_SPRINT4_' + role + '_USERNAME'] ||
                   process.env['BIGBUCKZ_SPRINT3_' + role + '_USERNAME'];
  const password = process.env['BIGBUCKZ_SPRINT4_' + role + '_PASSWORD'] ||
                   process.env['BIGBUCKZ_SPRINT3_' + role + '_PASSWORD'];
  if (!username || !password) throw new Error('Missing credential secrets for ' + role);
  return { username, password };
}
async function login(page, role) {
  allowRun();
  await page.addInitScript(origin => { window.__BIGBUCKZ_API_BASE_URL = origin; }, new URL(api).origin);
  const {username,password} = credentials(role);
  await signIn(page, username, password);
  await expect(page.locator('[data-user-role]')).toContainText(
    role === 'ADMIN' ? /Admin/i : new RegExp(role, 'i'));
}
async function open(page, filename) {
  await page.goto('/pages/' + filename);
  await expect(page.locator('body')).toBeVisible();
}
async function evidence(page, info) {
  // NEVER screenshot the login form / credentials. Capture only post-login pages.
  const match = info.title.match(/TC-S4-RD-\d{3}/);
  const testId = match?.[0] || 'NO-ID';
  const folder = path.resolve('artifacts/sprint4/evidence', testId);
  fs.mkdirSync(folder, {recursive:true});
  const name = '01_assertion_passed.png';
  const screenshot = await page.screenshot({path:path.join(folder,name),fullPage:true,animations:'disabled'});
  await info.attach(name,{body:screenshot,contentType:'image/png'});
  const summary = {testId, title:info.title, role:info.title.split(' ')[1], result:'PASS',
    pagePath:new URL(page.url()).pathname, timestamp:new Date().toISOString()};
  fs.writeFileSync(path.join(folder,'assertion.json'),JSON.stringify(summary,null,2));
}
function register(role, area, req, label, fn) {
  const id = 'TC-S4-RD-' + String(++serial).padStart(3,'0');
  test(id + ' ' + role + ' ' + area + ' [req ' + req + '] ' + label, async ({page},info) => {
    // Never capture a login failure: the password field may still be populated.
    await login(page,role);
    try {
      await fn(page);
      await evidence(page,info);
    } catch (failure) {
      const folder = path.resolve('artifacts/sprint4/evidence',id);
      fs.mkdirSync(folder,{recursive:true});
      const name = '99_assertion_failed.png';
      try {
        const screenshot=await page.screenshot({path:path.join(folder,name),fullPage:true,animations:'disabled'});
        await info.attach(name,{body:screenshot,contentType:'image/png'});
      } catch { /* Preserve the original test assertion on screenshot capture failure. */ }
      fs.writeFileSync(path.join(folder,'assertion.json'),JSON.stringify({
        testId:id, title:info.title, result:'FAIL', pagePath:new URL(page.url()).pathname,
        timestamp:new Date().toISOString()
      },null,2));
      throw failure;
    }
  });
}
async function firstAccount(page) {
  await open(page,'accounts.html');
  const row = page.locator('#accountsBody tr.account-row').first();
  await expect(row).toBeVisible({timeout:30000});
  const id = await row.getAttribute('data-id');
  expect(id).toMatch(/^\d+$/);
  return id;
}
async function accountLedger(page) {
  const id = await firstAccount(page);
  await open(page,'ledger.html?id='+encodeURIComponent(id));
  await expect(page.locator('#ledgerError')).toBeHidden({timeout:30000});
  await expect(page.locator('#ledgerAccountNumber')).not.toBeEmpty();
  return id;
}
async function adjustments(page) {
  await open(page,'adjusting-entries.html');
  await expect(page.locator('#adjustmentError')).toBeHidden({timeout:30000});
}
async function report(page, filename) {
  await open(page,filename+'.html');
  // The reports do not auto-generate on page load: click the actual UI control.
  await page.locator('#generateReport').click();
  await expect(page.locator('#reportContent')).toBeVisible({timeout:30000});
  await expect(page.locator('#reportError')).toBeHidden({timeout:30000});
}
function amount(text) {
  const n=Number(String(text).replace(/[^0-9.-]/g,''));
  if(!Number.isFinite(n))throw new Error('Non-finite displayed money: '+text);
  return n;
}
async function checkMoney(locator) {
  // The page renders an initial placeholder while the async ledger API loads.
  // Wait for the actual formatted amount instead of reading the placeholder.
  await expect(locator).toHaveText(/-?\$[\d,]+\.\d{2}/, { timeout: 30000 });
}

// Cross-role, real read-only UI checks. Different assertions per test.
for (const role of roles) {
  register(role,'DASH','93,104','authenticated identity visible',async p => {
    await expect(p.locator('[data-user-name]')).not.toBeEmpty();
  });
  register(role,'DASH','85,96','authenticated role displayed',async p => {
    await expect(p.locator('[data-user-role]')).toContainText(role==='ADMIN'?/Admin/i:new RegExp(role,'i'));
  });
  register(role,'DASH','93,104','dashboard has active navigation',async p => {
    await expect(p.locator('.sidebar .nav a').first()).toBeVisible();
  });
  register(role,'COA','94,105,116','account listing heading and table',async p => {
    await open(p,'accounts.html');await expect(p.getByRole('heading',{name:'Chart of Accounts'})).toBeVisible();
    await expect(p.locator('#accountsBody tr.account-row').first()).toBeVisible();
  });
  register(role,'COA','94,105,116','account number is linked',async p => {
    await firstAccount(p);
    await expect(p.locator('#accountsBody tr.account-row').first().locator('a.account-ledger-link').first())
      .toHaveAttribute('href',/ledger\.html\?id=\d+/);
  });
  register(role,'COA','94,105,116','account name is linked',async p => {
    await firstAccount(p);
    await expect(p.locator('#accountsBody tr.account-row').first().locator('a.account-ledger-link').nth(1))
      .toHaveAttribute('href',/ledger\.html\?id=\d+/);
  });
  register(role,'COA','94,105,116','name and number resolve same account ID',async p => {
    const id=await firstAccount(p);
    const links=await p.locator('#accountsBody tr.account-row').first().locator('a.account-ledger-link').evaluateAll(
      els=>els.map(el=>new URL(el.href).searchParams.get('id')));
    expect(links.slice(0,2)).toEqual([id,id]);
  });
  register(role,'COA','92,103','account search field available',async p => {
    await open(p,'accounts.html');await expect(p.locator('#accountSearch')).toBeVisible();
  });
  register(role,'COA','92,103','category filter available',async p => {
    await open(p,'accounts.html');await expect(p.locator('#categoryFilter')).toBeVisible();
  });
  register(role,'COA','92,103','account filters clear without mutation',async p => {
    await open(p,'accounts.html');await p.locator('#accountSearch').fill('UNLIKELY_S4_FILTER');
    await p.locator('#clearFilters').click();await expect(p.locator('#accountSearch')).toHaveValue('');
  });
  register(role,'LEDGER','95,107,118','ledger shows account name and number',async p => {
    await accountLedger(p);await expect(p.locator('#ledgerAccountName')).not.toBeEmpty();
    await expect(p.locator('#ledgerAccountNumber')).not.toBeEmpty();
  });
  register(role,'LEDGER','118','ledger exposes opening balance',async p => {
    await accountLedger(p);await checkMoney(p.locator('#ledgerInitialBalance'));
  });
  register(role,'LEDGER','117','ledger PR column follows Description',async p => {
    await accountLedger(p);
    expect((await p.locator('.accounting-ledger-table th').allTextContents()).map(x=>x.trim()))
      .toEqual(['Date','Description','PR','Debit','Credit','Balance']);
  });
  register(role,'LEDGER','118','ledger debit and credit columns visible',async p => {
    await accountLedger(p);
    await expect(p.locator('.accounting-ledger-table thead')).toContainText('Debit');
    await expect(p.locator('.accounting-ledger-table thead')).toContainText('Credit');
  });
  register(role,'LEDGER','119','ledger from-date filter accepts a date',async p => {
    await accountLedger(p);await p.locator('#ledgerFrom').fill('2026-01-01');
    await expect(p.locator('#ledgerFrom')).toHaveValue('2026-01-01');
  });
  register(role,'LEDGER','119','ledger to-date filter accepts a date',async p => {
    await accountLedger(p);await p.locator('#ledgerTo').fill('2026-12-31');
    await expect(p.locator('#ledgerTo')).toHaveValue('2026-12-31');
  });
  register(role,'LEDGER','119','ledger account-name search accepts text',async p => {
    await accountLedger(p);await p.locator('#ledgerAccountSearch').fill('Cash');
    await expect(p.locator('#ledgerAccountSearch')).toHaveValue('Cash');
  });
  register(role,'LEDGER','119','ledger amount filter accepts cents',async p => {
    await accountLedger(p);await p.locator('#ledgerAmount').fill('12.75');
    await expect(p.locator('#ledgerAmount')).toHaveValue('12.75');
  });
  register(role,'LEDGER','119','ledger clear removes combined criteria',async p => {
    await accountLedger(p);await p.locator('#ledgerAccountSearch').fill('Cash');
    await p.locator('#ledgerAmount').fill('12.75');
    await p.locator('#clearLedgerFilters').click();
    await expect(p.locator('#ledgerAccountSearch')).toHaveValue('');
    await expect(p.locator('#ledgerAmount')).toHaveValue('');
  });
  register(role,'LEDGER','94,105','ledger metadata offers account detail link',async p => {
    const id=await accountLedger(p);
    await expect(p.locator('#detailsLink')).toHaveAttribute('href','account-details.html?id='+id);
  });
  register(role,'ADJUSTMENTS','88,101','adjustment status tabs exist',async p => {
    await adjustments(p);for(const status of ['PENDING','APPROVED','REJECTED','DRAFT']) {
      await expect(p.locator('[data-status="'+status+'"]')).toHaveCount(1);
    }
  });
  register(role,'ADJUSTMENTS','91,102','pending filter activates',async p => {
    await adjustments(p);await p.locator('[data-status="PENDING"]').click();
    await expect(p.locator('[data-status="PENDING"]')).toHaveClass(/active/);
  });
  register(role,'ADJUSTMENTS','89,101','approved filter activates',async p => {
    await adjustments(p);await p.locator('[data-status="APPROVED"]').click();
    await expect(p.locator('[data-status="APPROVED"]')).toHaveClass(/active/);
  });
  register(role,'ADJUSTMENTS','90,101','rejected filter activates',async p => {
    await adjustments(p);await p.locator('[data-status="REJECTED"]').click();
    await expect(p.locator('[data-status="REJECTED"]')).toHaveClass(/active/);
  });
  register(role,'ADJUSTMENTS','92,103','account-name filter accepts text',async p => {
    await adjustments(p);await p.locator('#adjustmentAccount').fill('Cash');
    await expect(p.locator('#adjustmentAccount')).toHaveValue('Cash');
  });
  register(role,'ADJUSTMENTS','92,103','amount filter accepts cents',async p => {
    await adjustments(p);await p.locator('#adjustmentAmount').fill('13.25');
    await expect(p.locator('#adjustmentAmount')).toHaveValue('13.25');
  });
  register(role,'ADJUSTMENTS','91,102','date-range inputs exist',async p => {
    await adjustments(p);await expect(p.locator('#adjustmentFrom')).toHaveAttribute('type','date');
    await expect(p.locator('#adjustmentTo')).toHaveAttribute('type','date');
  });
  register(role,'ADJUSTMENTS','91,102','clear resets all input filters',async p => {
    await adjustments(p);await p.locator('#adjustmentAccount').fill('Cash');
    await p.locator('#adjustmentAmount').fill('10.25');
    await p.locator('#clearAdjustmentFilters').click();
    await expect(p.locator('#adjustmentAccount')).toBeEmpty();
    await expect(p.locator('#adjustmentAmount')).toBeEmpty();
  });
  register(role,'EVENT','93,104','event log page heading',async p => {
    await open(p,'event-logs.html');
    await expect(p.getByRole('heading',{name:'Accounting Event Logs'})).toBeVisible();
  });
  register(role,'EVENT','93,104','event action filter present',async p => {
    await open(p,'event-logs.html');await expect(p.locator('#actionFilter')).toBeVisible();
  });
  register(role,'EVENT','93,104','event date range present',async p => {
    await open(p,'event-logs.html');await expect(p.locator('#fromFilter')).toBeVisible();
    await expect(p.locator('#toFilter')).toBeVisible();
  });
  register(role,'EVENT','93,104','event search field present',async p => {
    await open(p,'event-logs.html');await expect(p.locator('#searchFilter')).toBeVisible();
  });
}

// Manager-only financial reports. Independent live calculations, table links and export controls.
const reports=[
  ['trial-balance','Trial Balance',null,'85,94', ['#totalDebits','#totalCredits','#balanceMessage']],
  ['income-statement','Income Statement',true,'85,94', ['#summaryRevenue','#summaryExpenses','#summaryNetIncome']],
  ['balance-sheet','Balance Sheet',null,'85,94', ['#summaryAssets','#summaryLiabilities','#summaryEquity','#balanceMessage']],
  ['retained-earnings','Retained Earnings Statement',true,'85', ['#beginningRetained','#netIncome','#endingRetained']]
];
for (const [slug,title,period,req,totals] of reports) {
  const openReport = p=>report(p,slug);
  register('MANAGER','REPORT',req,slug+' opens with correct heading',async p=>{
    await openReport(p);await expect(p.getByRole('heading',{name:title})).toBeVisible();
  });
  register('MANAGER','REPORT',req,slug+' has correct date control(s)',async p=>{
    await openReport(p);
    if(period){await expect(p.locator('#fromDate')).toHaveAttribute('type','date');
      await expect(p.locator('#toDate')).toHaveAttribute('type','date');}
    else await expect(p.locator('#asOfDate')).toHaveAttribute('type','date');
  });
  register('MANAGER','REPORT',req,slug+' Generate button enabled',async p=>{
    await openReport(p);await expect(p.locator('#generateReport')).toBeEnabled();
  });
  register('MANAGER','REPORT',req,slug+' PDF download button enabled',async p=>{
    await openReport(p);await expect(p.locator('#downloadPdf')).toBeEnabled();
  });
  register('MANAGER','REPORT',req,slug+' HTML download button enabled',async p=>{
    await openReport(p);await expect(p.locator('#downloadHtml')).toBeEnabled();
  });
  register('MANAGER','REPORT',req,slug+' Print button available',async p=>{
    await openReport(p);await expect(p.locator('#printReport')).toBeEnabled();
  });
  register('MANAGER','REPORT',req,slug+' email button available without sending',async p=>{
    await openReport(p);await expect(p.locator('#emailReport')).toBeEnabled();
  });
  register('MANAGER','REPORT',req,slug+' output has no visible loading error',async p=>{
    await openReport(p);await expect(p.locator('#reportError')).toBeHidden();
  });
  register('MANAGER','REPORT',req,slug+' report content visible after API load',async p=>{
    await openReport(p);await expect(p.locator('#reportContent')).toBeVisible();
  });
  register('MANAGER','REPORT',req,slug+' financial totals are formatted in cents',async p=>{
    await openReport(p);
    for(const total of totals.filter(x=>x!=='#balanceMessage'))await checkMoney(p.locator(total));
  });
  if (!period) {
    register('MANAGER','REPORT',req,slug+' real account number links to ledger',async p=>{
      await openReport(p);await expect(p.locator('#reportRows tr a.account-ledger-link').first())
        .toHaveAttribute('href',/ledger\.html\?id=\d+/);
    });
    register('MANAGER','REPORT',req,slug+' distinct account name and number links',async p=>{
      await openReport(p);const row=p.locator('#reportRows tr').filter({has:p.locator('a.account-ledger-link')}).first();
      const links=await row.locator('a.account-ledger-link').evaluateAll(els=>els.map(x=>x.getAttribute('href')));
      expect(links.length).toBe(2);expect(links[0]).toBe(links[1]);
    });
  }
}
register('MANAGER','ACCOUNTING','85','trial balance summary debit equals credit',async p=>{
  await report(p,'trial-balance');
  const d=amount(await p.locator('#totalDebits').textContent());
  const c=amount(await p.locator('#totalCredits').textContent());
  expect(Math.abs(d-c)).toBeLessThan(0.005);
});
register('MANAGER','ACCOUNTING','85','income statement net equals revenue minus expenses',async p=>{
  await report(p,'income-statement');
  const r=amount(await p.locator('#summaryRevenue').textContent());
  const e=amount(await p.locator('#summaryExpenses').textContent());
  const n=amount(await p.locator('#summaryNetIncome').textContent());
  expect(Math.abs((r-e)-n)).toBeLessThan(0.005);
});
register('MANAGER','ACCOUNTING','85','balance sheet assets equal liabilities plus equity',async p=>{
  await report(p,'balance-sheet');
  const a=amount(await p.locator('#summaryAssets').textContent());
  const l=amount(await p.locator('#summaryLiabilities').textContent());
  const e=amount(await p.locator('#summaryEquity').textContent());
  expect(Math.abs(a-(l+e))).toBeLessThan(0.005);
});
register('MANAGER','ACCOUNTING','85','retained earnings bridge includes direct changes',async p=>{
  await report(p,'retained-earnings');
  const val=id=>p.locator(id).textContent().then(amount);
  const begin=await val('#beginningRetained'),net=await val('#netIncome');
  const dividends=await val('#periodDividends'),direct=await val('#directReChange');
  const end=await val('#endingRetained');
  expect(Math.abs(begin+net-dividends+direct-end)).toBeLessThan(0.005);
});

// Negative manager-only access checks for both other roles on all four report pages.
for(const role of ['ADMIN','ACCOUNTANT']){
  for(const [slug,,,req] of reports){
    register(role,'SECURITY',req,slug+' visibly rejects non-manager role',async p=>{
      await open(p,slug+'.html');await expect(p.locator('#reportError'))
        .toContainText('Managers only');
    });
    register(role,'SECURITY',req,slug+' blocks Generate button',async p=>{
      await open(p,slug+'.html');await expect(p.locator('#generateReport')).toBeDisabled();
    });
    register(role,'SECURITY',req,slug+' blocks emailing financial report',async p=>{
      await open(p,slug+'.html');await expect(p.locator('#emailReport')).toBeDisabled();
    });
  }
}
