import { test, expect } from '@playwright/test';
import { readFileSync, mkdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { signInWithDiagnostics } from './login-helper.mjs';

const source=JSON.parse(readFileSync(new URL('./solved-problem.json',import.meta.url),'utf8'));
const ROOT=path.resolve('artifacts/sprint3/five-line-posting');
const FRONT='https://bigbuckz-frontend.onrender.com';
const API='https://bigbuckz.onrender.com';
const CONFIRM='APPROVE ONE FIVE LINE JOURNAL';
const sanitize=x=>String(x||'').slice(0,300);

test('TC-S3-FIVE-001 five-line source journal through accountant, manager, and ledger',async({page},info)=>{
  test.setTimeout(600_000);
  if(process.env.BIGBUCKZ_SPRINT3_FIVE_CONSENT!==CONFIRM ||
     process.env.BIGBUCKZ_SPRINT3_STAGING_URL!==FRONT ||
     process.env.BIGBUCKZ_SPRINT3_STAGING_API_URL!==API)
    throw new Error('Exact consent and approved live BigBuckz origins required.');
  for(const role of ['ACCOUNTANT','MANAGER']) {
    if(!process.env['BIGBUCKZ_SPRINT3_'+role+'_USERNAME'] ||
       !process.env['BIGBUCKZ_SPRINT3_'+role+'_PASSWORD'])
      throw new Error('Missing '+role+' credentials');
  }
  const [day,encoded]=source.regular[0];
  const lines=encoded.split(';').map(item=>{
    const cut=item.lastIndexOf(':');const signed=Number(item.slice(cut+1));
    if(!Number.isFinite(signed)||signed===0)throw new Error('Invalid solved source amount');
    return {name:item.slice(0,cut), side:signed>0?'DEBIT':'CREDIT', cents:Math.round(Math.abs(signed)*100)};
  });
  expect(lines).toHaveLength(5);
  expect(lines.filter(x=>x.side==='DEBIT').reduce((n,x)=>n+x.cents,0)).toBe(2025000);
  expect(lines.filter(x=>x.side==='CREDIT').reduce((n,x)=>n+x.cents,0)).toBe(2025000);

  const runId=process.env.GITHUB_RUN_ID||String(Date.now());
  // The same job rerun uses the same identifier. Always inspect past journals before rerunning.
  const title='SP FIVE LINE '+runId+' - SOURCE 01 - PERMANENT POSTING';
  const report={runId,title,sourceIndex:1,status:'STARTED',journalId:null,
    lines:[],submission:null,approval:null,ledgerChecks:[],errors:[]};
  mkdirSync(ROOT,{recursive:true});
  const save=()=>writeFileSync(path.join(ROOT,'five-line-reconciliation.json'),JSON.stringify(report,null,2));
  const uiError=async selector=>sanitize((await page.locator(selector).textContent().catch(()=>''))?.trim());
  const screenshot=async label=>{
    const file=String(report.lines.length).padStart(2,'0')+'_'+label.replace(/[^a-z0-9_-]/gi,'_')+'.png';
    const buffer=await page.screenshot({path:path.join(ROOT,file),fullPage:true,animations:'disabled'});
    await info.attach(file,{body:buffer,contentType:'image/png'});
  };
  const result=async response=>{
    const json=await response.json().catch(()=>null);
    return {http:response.status(),code:sanitize(json?.code||json?.errorCode),
      message:sanitize(json?.message||json?.error),
      journalId:json?.journal?.id??null,status:json?.journal?.status??null,
      count:Array.isArray(json?.lines)?json.lines.length:null};
  };
  const waitFor=(method,endpoint)=>page.waitForResponse(response=>
    response.request().method()===method&&new URL(response.url()).pathname===endpoint,{timeout:45000});

  save();
  try{
    await page.addInitScript(api=>{window.__BIGBUCKZ_API_BASE_URL=api;},API);
    await signInWithDiagnostics(page,'ACCOUNTANT',info,{clearSession:true});
    report.status='ACCOUNTANT_LOGGED_IN';save();await screenshot('accountant_dashboard');
    await page.goto('/pages/journal-entry.html');
    await expect.poll(()=>page.locator('#accountOptions option').count(),{timeout:45000}).toBeGreaterThanOrEqual(5);
    const options=await page.locator('#accountOptions option').evaluateAll(nodes=>nodes.map(n=>n.value));
    const custom=JSON.parse(process.env.BIGBUCKZ_SPRINT3_ACCOUNT_MAPPING_JSON||'{}');
    for(const line of lines){
      const wanted=String(custom[line.name]||line.name).trim().toLowerCase();
      const found=options.filter(option=>option.split('—').slice(1).join('—').trim().toLowerCase()===wanted);
      if(found.length!==1)throw new Error('PRE-WRITE ACCOUNT MAPPING: '+line.name+' has '+found.length+' active matches');
      line.label=found[0];
    }
    report.accountMapping=Object.fromEntries(lines.map(x=>[x.name,x.label]));save();
    // Abort a GitHub job re-run if this run ID already created the same journal.
    // Search by date in bounded pages, and fail closed if we cannot exhaust results.
    const existing=await page.evaluate(async ({title,day})=>{
      const {journalApi}=await import('/js/journal-api.js');
      let checked=0;
      for(let offset=0;offset<5000;offset+=500){
        const rows=await journalApi.getJournals({from:day,to:day,limit:500,offset});
        if(!Array.isArray(rows))throw new Error('Unexpected journal search response');
        if(rows.some(x=>x.description===title))return {duplicate:true,checked:checked+rows.length};
        checked+=rows.length;
        if(rows.length<500)return {duplicate:false,checked};
      }
      throw new Error('Existing-journal scan exceeded 5000 entries; refusing to post');
    },{title,day:'2010-'+day});
    report.duplicatePreflight=existing;save();
    if(existing.duplicate)throw new Error('Existing journal with this run ID already exists. Do not rerun this posting job.');

    await screenshot('all_five_accounts_verified');
    await page.locator('#entryDate').fill('2010-'+day);
    await page.locator('#journalDescription').fill(title);
    const createdPending=waitFor('POST','/api/journals');
    await page.locator('#saveDraft').click();
    const created=await createdPending, createdResult=await result(created);
    report.created=createdResult;save();
    if(!created.ok())throw new Error('Draft create HTTP '+createdResult.http+' '+createdResult.message);
    const id=String(createdResult.journalId||'');
    if(!/^\d+$/.test(id))throw new Error('Create response did not contain a journal ID');
    report.journalId=id;report.status='DRAFT_CREATED';save();
    await expect(page.locator('#draftStatus')).toContainText('DRAFT',{timeout:30000});
    await screenshot('draft_created');

    for(let i=0;i<lines.length;i++){
      const line=lines[i],nth=i+1;
      await page.locator('#lineAccount').fill(line.label);
      await page.locator('#lineSide').selectOption(line.side);
      await page.locator('#lineAmount').fill((line.cents/100).toFixed(2));
      await page.locator('#lineDescription').fill('Solved source entry 1 line '+nth);
      const entry={n:nth,account:line.name,side:line.side,cents:line.cents,http:null,serverLines:null};
      report.lines.push(entry);report.status='SAVING_LINE_'+nth;save();
      const pending=waitFor('POST','/api/journals/'+id+'/lines');
      await page.locator('#saveLine').click();
      const response=await pending, body=await result(response);
      entry.http=body.http;entry.serverLines=body.count;entry.code=body.code;entry.message=body.message;save();
      if(!response.ok())throw new Error('Line '+nth+' HTTP '+body.http+' '+body.code+' '+body.message);
      if(body.count!==null&&body.count!==nth)throw new Error('Line '+nth+' server count '+body.count+' expected '+nth);
      await expect(page.locator('#journalLines tr')).toHaveCount(nth,{timeout:30000});
      if(await page.locator('#journalError').isVisible())throw new Error('Line '+nth+' UI: '+await uiError('#journalError'));
      report.status='LINE_'+nth+'_SAVED';save();await screenshot('line_'+nth+'_saved');
    }
    await expect(page.locator('#balanceState')).toHaveText('Balanced');
    await expect(page.locator('#debitTotal')).toContainText('20,250.00');
    await expect(page.locator('#creditTotal')).toContainText('20,250.00');
    await page.reload();
    await expect(page.locator('#draftStatus')).toContainText('DRAFT',{timeout:30000});
    await expect(page.locator('#journalLines tr')).toHaveCount(5,{timeout:30000});
    await expect(page.locator('#submitJournal')).toBeEnabled();
    report.status='FIVE_LINES_PERSISTED';save();await screenshot('five_lines_balanced_after_reload');

    const submitPending=waitFor('PUT','/api/journals/'+id+'/submit');
    await page.locator('#submitJournal').click();
    const submitted=await submitPending, submittedResult=await result(submitted);
    report.submission=submittedResult;report.status='SUBMIT_RESPONSE_RECEIVED';save();
    if(!submitted.ok()||submittedResult.status!=='PENDING')
      throw new Error('Submit HTTP '+submittedResult.http+' status '+submittedResult.status+' '+submittedResult.message);
    await expect(page.locator('#draftStatus')).toContainText('PENDING',{timeout:30000});
    report.status='PENDING';save();await screenshot('accountant_submitted_pending');

    await signInWithDiagnostics(page,'MANAGER',info,{clearSession:true});
    await page.goto('/pages/journal-detail.html?id='+id);
    await expect(page.locator('#detailStatus')).toContainText('PENDING',{timeout:30000});
    await expect(page.locator('#approveJournal')).toBeEnabled();
    await screenshot('manager_reviews_five_lines');
    page.once('dialog',dialog=>dialog.accept());
    const approvePending=waitFor('PUT','/api/journals/'+id+'/approve');
    await page.locator('#approveJournal').click();
    const approved=await approvePending, approvedResult=await result(approved);
    report.approval=approvedResult;report.status='APPROVAL_RESPONSE_RECEIVED';save();
    if(!approved.ok()||approvedResult.status!=='APPROVED')
      throw new Error('Approval HTTP '+approvedResult.http+' status '+approvedResult.status+' '+approvedResult.message);
    await expect(page.locator('#detailStatus')).toContainText('APPROVED',{timeout:30000});
    report.status='APPROVED_POSTING_PERMANENT';save();await screenshot('manager_approved');

    const ledgerLinks=await page.locator('#detailLines a.account-ledger-link').evaluateAll(nodes =>
      nodes.map(n=>({label:n.textContent.trim(),href:n.getAttribute('href')})));
    for(const line of lines){
      const match=ledgerLinks.filter(x=>x.label.toLowerCase()===line.label.toLowerCase());
      if(match.length!==1)throw new Error('Expected one journal ledger link for '+line.name+', found '+match.length);
      const accountId=new URL(match[0].href,FRONT+'/pages/').searchParams.get('id');
      if(!/^\d+$/.test(String(accountId)))throw new Error('Missing ledger link for '+line.name);
      await page.goto('/pages/ledger.html?id='+accountId);
      await page.locator('#ledgerFrom').fill('2010-04-01');
      await page.locator('#ledgerTo').fill('2010-04-30');
      await page.locator('#applyLedgerFilters').click();
      await expect(page.locator('#ledgerError')).toBeHidden({timeout:30000});
      await expect(page.locator('#ledgerBody')).toContainText(id,{timeout:30000});
      const row=page.locator('#ledgerBody tr').filter({has:page.locator('a[href="journal-detail.html?id='+id+'"]')}).first();
      await expect(row).toBeVisible();
      await expect(row).toContainText((line.cents/100).toLocaleString('en-US',{minimumFractionDigits:2,maximumFractionDigits:2}));
      report.ledgerChecks.push({account:line.name,accountId,found:true,side:line.side,cents:line.cents});
      save();await screenshot('ledger_'+line.name.replace(/\s+/g,'_'));
    }
    report.status='PASSED_FIVE_LINE_POSTED';report.completedAt=new Date().toISOString();save();
  }catch(error){
    report.status='FAILED_CHECK_PERSISTED_STATE_BEFORE_RETRY';
    report.errors.push(sanitize(error.message));
    save();
    await page.locator('#password').fill('').catch(()=>{});
    await screenshot('failure').catch(()=>{});
    throw error;
  }finally{save();}
});
