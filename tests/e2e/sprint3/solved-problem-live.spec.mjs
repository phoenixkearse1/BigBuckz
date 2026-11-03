import { test, expect } from '@playwright/test';
import { readFileSync, mkdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { signInWithDiagnostics } from './login-helper.mjs';

const source = JSON.parse(readFileSync(new URL('./solved-problem.json', import.meta.url), 'utf8'));
const ROOT = 'artifacts/sprint3/solved-problem';
const FRONT = 'https://bigbuckz-frontend.onrender.com';
const API = 'https://bigbuckz.onrender.com';
const ACK = 'I ACCEPT PERMANENT LEDGER POSTINGS';
const allRows = [...source.regular, ...source.adjustments];
function parse(s) {
  return s.split(';').map(v => {
    const n = v.lastIndexOf(':');
    return { accountName: v.slice(0, n), signedCents: Math.round(Number(v.slice(n + 1))*100) };
  });
}
function approveGate() {
  if (process.env.BIGBUCKZ_SPRINT3_LIVE_TESTING !== 'YES' || process.env.BIGBUCKZ_SPRINT3_LIVE_ACK !== ACK)
    throw new Error('Explicit live-posting approval required. This test is not read-only.');
  if (process.env.BIGBUCKZ_SPRINT3_STAGING_URL !== FRONT || process.env.BIGBUCKZ_SPRINT3_STAGING_API_URL !== API)
    throw new Error('Production acceptance test must use the exact approved BigBuckz frontend and API hosts.');
  for (const role of ['ADMIN','MANAGER','ACCOUNTANT']) {
    if (!process.env[`BIGBUCKZ_SPRINT3_${role}_USERNAME`] || !process.env[`BIGBUCKZ_SPRINT3_${role}_PASSWORD`])
      throw new Error(`Missing credentials for ${role}.`);
  }
}
async function screenshot(page, info, step, label) {
  mkdirSync(ROOT, { recursive: true });
  const filename=`${String(step).padStart(3,'0')}_${label.replace(/[^a-z0-9_-]/gi,'_')}.png`;
  const body=await page.screenshot({path:path.join(ROOT,filename), fullPage:true, animations:'disabled'});
  await info.attach(filename,{body,contentType:'image/png'});
}
async function preflight(page) {
  const accounts=await page.evaluate(async ()=>{
    const {api}=await import('/js/api.js');
    return api.getAccounts({active:'true'});
  });
  const names=[...new Set([...allRows, ['04-30', source.closing]].flatMap(([,s])=>parse(s).map(x=>x.accountName)))];
  const mapping={};
  const custom=process.env.BIGBUCKZ_SPRINT3_ACCOUNT_MAPPING_JSON?JSON.parse(process.env.BIGBUCKZ_SPRINT3_ACCOUNT_MAPPING_JSON):{};
  const missing=[];
  for (const name of names) {
    const exact=(custom[name]||name).trim().toLowerCase();
    const found=accounts.filter(x=>String(x.accountName||'').trim().toLowerCase()===exact);
    if(found.length!==1 || !found[0].accountId) missing.push(`${name}: ${found.length} matching active account(s)`);
    else mapping[name]={id:found[0].accountId,label:`${found[0].accountNumber} — ${found[0].accountName}`};
  }
  if(missing.length) throw new Error('PREFLIGHT FAILED BEFORE WRITES. Map/create required accounts first: '+missing.join('; '));
  return mapping;
}
async function createAndSubmit(page, item, map, prefix, onProgress = () => {}) {
  const [date, encoded] = item;
  const lines = parse(encoded);
  const dr=lines.filter(x=>x.signedCents>0).reduce((a,x)=>a+x.signedCents,0);
  const cr=-lines.filter(x=>x.signedCents<0).reduce((a,x)=>a+x.signedCents,0);
  expect(dr).toBe(cr);
  await page.goto('/pages/journal-entry.html');
  await expect.poll(()=>page.locator('#accountOptions option').count()).toBeGreaterThan(1);
  await page.locator('#entryDate').fill('2010-'+date);
  await page.locator('#journalDescription').fill(prefix);
  await page.locator('#saveDraft').click();
  await expect(page.locator('#draftStatus')).toContainText('DRAFT',{timeout:45000});
  const id=new URL(page.url()).searchParams.get('id');
  expect(id).toMatch(/^\d+$/);
  onProgress({id, stage:'DRAFT_CREATED', linesSaved:0});
  let counter=0;
  for (const line of lines) {
    await page.locator('#lineAccount').fill(map[line.accountName].label);
    await page.locator('#lineSide').selectOption(line.signedCents>=0?'DEBIT':'CREDIT');
    await page.locator('#lineAmount').fill((Math.abs(line.signedCents)/100).toFixed(2));
    await page.locator('#lineDescription').fill(`${prefix} · line ${++counter}`);
    // Wait for the actual response instead of checking an initially-hidden error box.
    // An unsuccessful POST must NOT be repeated automatically on the live database.
    const resultPromise = page.waitForResponse(response =>
      response.request().method() === 'POST' &&
      new URL(response.url()).pathname === '/api/journals/' + id + '/lines',
      { timeout: 45_000 }
    );
    await page.locator('#saveLine').click();
    const result = await resultPromise;
    if (!result.ok()) {
      const payload = await result.json().catch(() => ({}));
      const code = String(payload.code || payload.errorCode || 'unknown').slice(0, 80);
      const message = String(payload.message || payload.error || 'no message').slice(0, 250);
      throw new Error('Journal ' + id + ', line ' + counter + ' (' + line.accountName +
        ') rejected: HTTP ' + result.status() + ', code=' + code + ', message=' + message);
    }
    const responseBody = await result.json().catch(() => null);
    const serverLines = responseBody?.lines?.length;
    if (serverLines !== undefined && serverLines !== counter) {
      throw new Error('Journal ' + id + ', line ' + counter +
        ': API returned HTTP ' + result.status() + ' but only ' + serverLines + ' saved line(s)');
    }
    try {
      await expect(page.locator('#journalLines tr')).toHaveCount(counter, {timeout: 20_000});
      await expect(page.locator('#journalError')).toBeHidden({timeout: 5_000});
    } catch (error) {
      const visibleError = (await page.locator('#journalError').textContent().catch(() => ''))?.trim() || '(none)';
      const rendered = await page.locator('#journalLines tr').count();
      throw new Error('Journal ' + id + ', line ' + counter +
        ': HTTP ' + result.status() + ', rendered ' + rendered +
        ' row(s), UI error: ' + visibleError.slice(0, 250));
    }
    onProgress({id, stage:'LINE_SAVED', linesSaved:counter});
  }
  await expect(page.locator('#balanceState')).toHaveText('Balanced');
  await page.locator('#submitJournal').click();
  await expect(page.locator('#draftStatus')).toContainText('PENDING',{timeout:45000});
  return {id, lines, dr, cr, date:'2010-'+date};
}
async function approve(page,id) {
  await page.goto('/pages/journal-detail.html?id='+id);
  await expect(page.locator('#detailStatus')).toContainText('PENDING',{timeout:45000});
  page.once('dialog',d=>d.accept());
  await page.locator('#approveJournal').click();
  await expect(page.locator('#detailStatus')).toContainText('APPROVED',{timeout:45000});
}
async function confirmLedger(page, map, journal) {
  const account=map[journal.lines[0].accountName];
  await page.goto('/pages/ledger.html?id='+account.id);
  await page.locator('#ledgerFrom').fill('2010-04-01');
  await page.locator('#ledgerTo').fill('2010-04-30');
  await page.locator('#applyLedgerFilters').click();
  await expect(page.locator('#ledgerError')).toBeHidden({timeout:45000});
  await expect(page.locator('#ledgerBody')).toContainText(journal.id,{timeout:45000});
}

test.describe('Full solved accounting problem — production approval run', () => {
  test.describe.configure({ retries:0, mode:'serial' });
  test('TC-S3-SOLVED-LIVE-001 full April journalizing, adjustments, manager approvals and close', async ({page},info) => {
    test.setTimeout(8_400_000);
    approveGate();
    const runTag=process.env.BIGBUCKZ_SPRINT3_RUN_TAG || String(Date.now());
    // One browser context => one continuous video of the complete demonstration.
    const record={runTag,source:source.title,mode:'LIVE',status:'IN_PROGRESS',expected:source.expected,journals:[],errors:[]};
    mkdirSync(ROOT,{recursive:true});
    const save=()=>writeFileSync(path.join(ROOT,'live-reconciliation.json'),JSON.stringify(record,null,2));
    let step=0;
    try {
      await signInWithDiagnostics(page,'ACCOUNTANT',info,{clearSession:true});
      await screenshot(page,info,++step,'accountant_dashboard');
      const map=await preflight(page); // No writes before all required account mappings are confirmed.
      record.accountMapping=Object.fromEntries(Object.entries(map).map(([n,x])=>[n,x.id]));
      save();
      await screenshot(page,info,++step,'account_mapping_preflight_passed');
      // All 21 source journals and six source adjustments, exactly as in the PDF.
      for(let i=0;i<allRows.length;i++) {
        const prefix=`SP ${runTag} ${String(i+1).padStart(2,'0')}/${allRows.length}`;
        const journal=await createAndSubmit(page,allRows[i],map,prefix, progress => {
          record.inProgressDraft = {...progress, sourceIndex:i+1, runTag};
          save();
        });
        record.inProgressDraft = null;
        record.journals.push({...journal,sourceIndex:i+1,status:'PENDING'});
        save();
        await screenshot(page,info,++step,`accountant_submitted_source_${i+1}`);
        await signInWithDiagnostics(page,'MANAGER',info,{clearSession:true});
        await approve(page,journal.id);
        record.journals.at(-1).status='APPROVED';
        save();
        await confirmLedger(page,map,journal);
        await screenshot(page,info,++step,`manager_approved_and_posted_${i+1}`);
        await signInWithDiagnostics(page,'ACCOUNTANT',info,{clearSession:true});
      }
      // Reconcile the delta created by this unique run against the PDF. Existing
      // production balances are intentionally excluded from this computation.
      const delta=new Map();
      for(const j of record.journals) for(const x of j.lines) {
        delta.set(x.accountName,(delta.get(x.accountName)||0)+x.signedCents);
      }
      for(const item of parse(source.balances)) {
        expect(delta.get(item.accountName)||0,`PDF balance delta for ${item.accountName}`).toBe(item.signedCents);
      }
      record.adjustedTrialBalanceReconciled=true;
      await screenshot(page,info,++step,'all_27_source_journals_reconciled');
      // Source page 11: one compound closing journal. Other production data isn't
      // closed or erased; this only posts the PDF's precisely balanced lines.
      const closing=await createAndSubmit(page,['04-30',source.closing],map,`SP ${runTag} CLOSING`, progress => {
        record.inProgressDraft = {...progress, sourceIndex:'CLOSE', runTag};
        save();
      });
      record.inProgressDraft = null;
      record.journals.push({...closing,sourceIndex:'CLOSE',status:'PENDING'});
      save();
      await screenshot(page,info,++step,'accountant_submits_pdf_closing_journal');
      await signInWithDiagnostics(page,'MANAGER',info,{clearSession:true});
      await approve(page,closing.id);
      record.journals.at(-1).status='APPROVED';
      save();
      await confirmLedger(page,map,closing);
      await screenshot(page,info,++step,'manager_approves_pdf_closing');
      await signInWithDiagnostics(page,'ADMIN',info,{clearSession:true});
      await page.goto('/pages/journal-detail.html?id='+closing.id);
      await expect(page.locator('#detailStatus')).toContainText('APPROVED');
      await expect(page.locator('#managerReview')).toBeHidden();
      await screenshot(page,info,++step,'admin_audits_closed_cycle');
      record.status='COMPLETED';
      record.completedAt=new Date().toISOString();
      save();
    } catch(error) {
      record.status='FAILED_WITH_POSSIBLE_PERSISTENT_POSTINGS';
      record.errors.push(error.message);
      save();
      throw error;
    }
  });
});
