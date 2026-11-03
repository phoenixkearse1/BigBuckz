const FRONT='https://bigbuckz-frontend.onrender.com';
const API='https://bigbuckz.onrender.com';
const CONFIRM='I ACCEPT PERMANENT LEDGER POSTINGS';
function origin(value,label) {
  if(!value) throw new Error(`${label} not configured`);
  const u=new URL(value);
  if(u.protocol!=='https:'||u.username||u.password||u.search||u.hash)
    throw new Error(`${label} must be a clean HTTPS origin`);
  return u.origin;
}
export function assertStaging() {
  const front=origin(process.env.BIGBUCKZ_SPRINT3_STAGING_URL,'Frontend');
  const api=origin(process.env.BIGBUCKZ_SPRINT3_STAGING_API_URL,'API');
  if(process.env.BIGBUCKZ_SPRINT3_LIVE_TESTING==='YES') {
    if(process.env.BIGBUCKZ_SPRINT3_LIVE_ACK!==CONFIRM)
      throw new Error('Missing explicit production write acknowledgment');
    if(front!==FRONT||api!==API)
      throw new Error('Live testing is restricted to the two explicitly approved hosts');
  } else {
    if(front===FRONT||api===API) throw new Error('Production requires explicit live mode');
    if(process.env.BIGBUCKZ_SPRINT3_DATABASE_ISOLATED!=='YES')
      throw new Error('Staging requires confirmed isolated database');
    if(!/(staging|stage|preview|test|dev)/i.test(new URL(front).hostname) ||
       !/(staging|stage|preview|test|dev)/i.test(new URL(api).hostname))
      throw new Error('Staging URLs must contain non-production identifiers');
  }
  for(const role of ['ADMIN','MANAGER','ACCOUNTANT']) {
    if(!process.env[`BIGBUCKZ_SPRINT3_${role}_USERNAME`]||!process.env[`BIGBUCKZ_SPRINT3_${role}_PASSWORD`])
      throw new Error(`Missing ${role} credentials`);
  }
  return {front,api};
}
export function roleCredentials(role) {
  return {username:process.env[`BIGBUCKZ_SPRINT3_${role}_USERNAME`],password:process.env[`BIGBUCKZ_SPRINT3_${role}_PASSWORD`]};
}
