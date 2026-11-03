const PRODUCTION_FRONT = 'https://bigbuckz-frontend.onrender.com';
const PRODUCTION_API = 'https://bigbuckz.onrender.com';
function origin(value, label) {
  if (!value) throw new Error(label + ' is missing.');
  const parsed = new URL(value);
  if (parsed.protocol !== 'https:' || parsed.username || parsed.password || parsed.search || parsed.hash)
    throw new Error(label + ' must be a clean HTTPS origin.');
  return parsed.origin;
}
export function assertStaging() {
  // Explicit user-approved live workflow. This ONLY approves this pair of exact hosts;
  // unknown URLs and hybrid production/staging targets are rejected.
  const front = origin(process.env.BIGBUCKZ_SPRINT3_STAGING_URL, 'Frontend URL');
  const api = origin(process.env.BIGBUCKZ_SPRINT3_STAGING_API_URL, 'Backend URL');
  const live = process.env.BIGBUCKZ_SPRINT3_LIVE_TESTING === 'YES';
  if (live) {
    if (process.env.BIGBUCKZ_SPRINT3_LIVE_ACK !== 'I ACCEPT PERMANENT LEDGER POSTINGS')
      throw new Error('Live run requires exact acknowledgment for permanent accounting entries.');
    if (front !== PRODUCTION_FRONT || api !== PRODUCTION_API)
      throw new Error('Live testing is restricted to the two explicitly approved BigBuckz production hosts.');
  } else {
    if (front === PRODUCTION_FRONT || api === PRODUCTION_API)
      throw new Error('Production requires the separate explicitly acknowledged live mode.');
    if (process.env.BIGBUCKZ_SPRINT3_DATABASE_ISOLATED !== 'YES')
      throw new Error('Separate staging database must be verified before staging writes.');
    if (!/(staging|stage|preview|test|dev)/i.test(new URL(front).hostname) ||
        !/(staging|stage|preview|test|dev)/i.test(new URL(api).hostname))
      throw new Error('Non-production testing requires recognizable staging hostnames.');
  }
  for (const role of ['ADMIN','MANAGER','ACCOUNTANT']) {
    if (!process.env['BIGBUCKZ_SPRINT3_' + role + '_USERNAME'] ||
        !process.env['BIGBUCKZ_SPRINT3_' + role + '_PASSWORD'])
      throw new Error('Missing Sprint 3 ' + role + ' credentials.');
  }
  return { front, api, live };
}
export function roleCredentials(role) {
  return {
    username: process.env['BIGBUCKZ_SPRINT3_' + role + '_USERNAME'],
    password: process.env['BIGBUCKZ_SPRINT3_' + role + '_PASSWORD']
  };
}
