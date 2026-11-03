const DENIED = new Set(['bigbuckz.onrender.com', 'bigbuckz-frontend.onrender.com']);
function stagingUrl(value, label) {
  if (!value) throw new Error(label + ' must be configured as a GitHub Actions repository variable.');
  const url = new URL(value);
  if (url.protocol !== 'https:' || DENIED.has(url.hostname.toLowerCase()))
    throw new Error(label + ' must be a dedicated HTTPS staging origin, never production.');
  if (!/(staging|stage|preview|test|dev)/i.test(url.hostname))
    throw new Error(label + ' host must visibly identify its isolated staging/test environment.');
  if (url.username || url.password || url.search || url.hash)
    throw new Error(label + ' must not contain user info, a query, or a fragment.');
  return url.origin;
}
export function assertStaging() {
  if (process.env.BIGBUCKZ_SPRINT3_DATABASE_ISOLATED !== 'YES')
    throw new Error('Set BIGBUCKZ_SPRINT3_DATABASE_ISOLATED=YES only AFTER verifying the staging backend uses a separate disposable database.');
  const front = stagingUrl(process.env.BIGBUCKZ_SPRINT3_STAGING_URL, 'BIGBUCKZ_SPRINT3_STAGING_URL');
  const api = stagingUrl(process.env.BIGBUCKZ_SPRINT3_STAGING_API_URL, 'BIGBUCKZ_SPRINT3_STAGING_API_URL');
  for (const role of ['ADMIN', 'MANAGER', 'ACCOUNTANT']) {
    if (!process.env['BIGBUCKZ_SPRINT3_' + role + '_USERNAME'] || !process.env['BIGBUCKZ_SPRINT3_' + role + '_PASSWORD'])
      throw new Error(role + ' staging login credentials missing (BIGBUCKZ_SPRINT3_' + role + '_USERNAME/PASSWORD).');
  }
  return { front, api };
}
export function roleCredentials(role) {
  return {
    username: process.env['BIGBUCKZ_SPRINT3_' + role + '_USERNAME'],
    password: process.env['BIGBUCKZ_SPRINT3_' + role + '_PASSWORD']
  };
}
