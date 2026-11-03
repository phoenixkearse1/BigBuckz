import { test, expect } from '@playwright/test';
import { mkdirSync, writeFileSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { signInWithDiagnostics } from './login-helper.mjs';
const source=JSON.parse(readFileSync(new URL('./solved-problem.json',import.meta.url),'utf8'));
const out=path.resolve('artifacts/sprint3/line-diagnostic');
test('TC-S3-DIAG-001 first two source journal lines save in a live draft without posting',async({page},info)=>{
  test.setTimeout(240000);
  if(process.env.BIGBUCKZ_SPRINT3_DIAG_CONSENT!=='CREATE ONE LIVE DRAFT' ||
     process.env.BIGBUCKZ_SPRINT3_STAGING_URL!=='https://bigbuckz-frontend.onrender.com' ||
     process.env.BIGBUCKZ_SPRINT3_STAGING_API_URL!=='https://bigbuckz.onrender.com')
    throw new Error('Requires explicit single-draft authorization and the two approved production hosts.');
  const runTag=String(process.env.GITHUB_RUN_ID||Date.now())+'-'+String(process.env.GITHUB_RUN_ATTEMPT||1);
  const title='SP DIAG '+runTag+' DO NOT SUBMIT';
  mkdirSync(out,{recursive:true});
  const report={runTag,title,status:'STARTED',journalId:null,lines:[],approved:false,submitted:false,errors:[]};
  const save=()=>writeFileSync(path.join(out,'draft-diagnostic.json'),JSON.stringify(report,null,2));
  const uiError=async()=>String(await page.locator('#journalError').textContent().catch(()=>'' )||'').trim().slice(0,240);
  const shot=async label=>{
    const name=String(report.lines.length).padStart(2,'0')+'_'+label+'.png';
    const body=await page.screenshot({path:path.join(out,name),fullPage:true,animations:'disabled'});
    await info.attach(name,{body,contentType:'image/png'});
  };
  const parse=async response=>{
    const b=await response.json().catch(()=>null);
    return {status:response.status(),code:String(b?.code||b?.errorCode||'').slice(0,60),
      message:String(b?.message||b?.error||'').slice(0,240),
      lineCount:Array.isArray(b?.lines)?b.lines.length:null,
      journalId:b?.journal?.id||null};
  };
  // The test never invokes these endpoints; block them even if the application does.
  await page.route(/\/api\/journals\/\d+\/(?:submit|approve|reject)(?:\?.*)?$/,r=>r.abort('blockedbyclient'));
  await page.addInitScript(api=>{window.__BIGBUCKZ_API_BASE_URL=api;},'https://bigbuckz.onrender.com');
  save();
  try{
    await signInWithDiagnostics(page,'ACCOUNTANT',info,{clearSession:true});
    await page.goto('/pages/journal-entry.html');
    await expect.poll(()=>page.locator('#accountOptions option').count(),{timeout:45000}).toBeGreaterThan(1);
    const [day,encoded]=source.regular[0];
    const lines=encoded.split(';').slice(0,2).map(raw=>{
      const i=raw.lastIndexOf(':');const signed=Number(raw.slice(i+1));
      return {name:raw.slice(0,i),side:signed>=0?'DEBIT':'CREDIT',amount:Math.abs(signed).toFixed(2)};
    });
    const custom=JSON.parse(process.env.BIGBUCKZ_SPRINT3_ACCOUNT_MAPPING_JSON||'{}');
    const options=await page.locator('#accountOptions option').evaluateAll(nodes=>nodes.map(n=>n.value));
    for(const line of lines){
      const target=String(custom[line.name]||line.name).trim().toLowerCase();
      const found=options.filter(s=>s.split('—').slice(1).join('—').trim().toLowerCase()===target);
      if(found.length!==1)throw new Error('PRE-WRITE: '+line.name+' mapped to '+found.length+' active accounts; exactly one required.');
      line.label=found[0];
    }
    await page.locator('#entryDate').fill('2010-'+day);
    await page.locator('#journalDescription').fill(title);
    const create=page.waitForResponse(r=>r.request().method()==='POST'&&new URL(r.url()).pathname==='/api/journals',{timeout:45000});
    await page.locator('#saveDraft').click();
    const created=await create;
    const createResult=await parse(created);
    report.createResponse=createResult;save();
    if(!created.ok())throw new Error('Draft create: HTTP '+createResult.status+' '+createResult.message);
    const id=String(createResult.journalId||'');
    if(!/^\d+$/.test(id))throw new Error('Draft creation returned no numeric journal ID');
    report.journalId=id;report.status='DRAFT_CREATED';save();
    await expect(page.locator('#draftStatus')).toContainText('DRAFT');
    await shot('draft_created');

    for(let i=0;i<lines.length;i++){
      const line=lines[i], n=i+1;
      await page.locator('#lineAccount').fill(line.label);
      await page.locator('#lineSide').selectOption(line.side);
      await page.locator('#lineAmount').fill(line.amount);
      await page.locator('#lineDescription').fill(title+' line '+n);
      const result={n,account:line.name,amount:line.amount,side:line.side,response:null,uiCount:null,uiError:null};
      report.lines.push(result);report.status='SAVING_LINE_'+n;save();
      const pending=page.waitForResponse(r=>r.request().method()==='POST'&&
        new URL(r.url()).pathname==='/api/journals/'+id+'/lines',{timeout:45000});
      await page.locator('#saveLine').click();
      const response=await pending;result.response=await parse(response);save();
      if(!response.ok())throw new Error('Line '+n+' HTTP '+result.response.status+
        ' code '+result.response.code+': '+result.response.message);
      if(result.response.lineCount!==null&&result.response.lineCount!==n)
        throw new Error('Line '+n+' server has '+result.response.lineCount+' lines');
      try{await expect(page.locator('#journalLines tr')).toHaveCount(n,{timeout:20000});}
      catch{
        result.uiCount=await page.locator('#journalLines tr').count();
        result.uiError=await uiError();
        throw new Error('Line '+n+' HTTP '+response.status()+' UI shows '+result.uiCount+' row(s); error '+result.uiError);
      }
      result.uiCount=await page.locator('#journalLines tr').count();
      result.uiError=await uiError();
      if(result.uiError)throw new Error('Line '+n+' visible UI error '+result.uiError);
      report.status='LINE_'+n+'_SAVED';save();
      await shot('line_'+n+'_saved');
    }
    await page.reload();
    await expect(page.locator('#draftStatus')).toContainText('DRAFT');
    await expect(page.locator('#journalLines tr')).toHaveCount(2);
    await expect(page.locator('#submitJournal')).toBeDisabled();
    report.status='PASSED_DRAFT_ONLY';save();await shot('after_reload');
  }catch(error){
    report.status='FAILED_DRAFT_MAY_REMAIN';
    report.errors.push(String(error.message).slice(0,500));
    report.uiError=await uiError().catch(()=>'');
    save();
    await page.locator('#password').fill('').catch(()=>{});
    await shot('failure').catch(()=>{});
    throw error;
  }finally{save();}
});
