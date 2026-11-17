import fs from 'node:fs';

const path='artifacts/sprint4/results.json';
const lines=['## Sprint 4 Browser Evidence — Run '+(process.env.GITHUB_RUN_NUMBER||'local'),''];
if (!fs.existsSync(path)) {
  lines.push('No browser result JSON was produced; inspect setup and test logs.');
} else {
  const report=JSON.parse(fs.readFileSync(path,'utf8'));
  let passed=0,failed=0,skipped=0;
  const errors=[];
  const walk=suites=>{
    for (const suite of suites||[]) {
      for (const spec of suite.specs||[]) {
        for (const test of spec.tests||[]) {
          const result=test.results?.at(-1);
          if (result?.status==='passed') passed++;
          else if (result?.status==='skipped') skipped++;
          else {
            failed++;
            errors.push((spec.title+' — '+(result?.error?.message||'unknown failure')
              .split('\n')[0]).slice(0,250).replaceAll('|','/'));
          }
        }
      }
      walk(suite.suites);
    }
  };
  walk(report.suites);
  lines.push('| Passed | Failed | Skipped |','|---:|---:|---:|',
    '| '+passed+' | '+failed+' | '+skipped+' |','');
  if(errors.length) lines.push('### Failed assertions','',...errors.map(e=>'- '+e));
}
const output=lines.join('\n')+'\n';
if(process.env.GITHUB_STEP_SUMMARY)fs.appendFileSync(process.env.GITHUB_STEP_SUMMARY,output);
else process.stdout.write(output);
