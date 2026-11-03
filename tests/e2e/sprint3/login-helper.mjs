import { expect } from '@playwright/test';
import { mkdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';

/**
 * Read-only login helper with safe diagnostics.
 * Never records credentials, cookies, tokens, login bodies, or response payloads.
 */
export async function signInWithDiagnostics(page, role, testInfo, options = {}) {
  const username = process.env[`BIGBUCKZ_SPRINT3_${role}_USERNAME`];
  const password = process.env[`BIGBUCKZ_SPRINT3_${role}_PASSWORD`];
  if (!username || !password) throw new Error(`Missing Sprint 3 ${role} username or password secret`);

  const responses = [];
  const watch = response => {
    const url = new URL(response.url());
    if (url.pathname === '/api/auth/login' || url.pathname === '/api/auth/csrf') {
      responses.push({ endpoint: url.pathname, status: response.status() });
    }
  };
  page.on('response', watch);
  try {
    if (options.clearSession) await page.context().clearCookies();
    await page.goto('/index.html');
    if (options.clearSession) {
      await page.evaluate(() => {
        localStorage.clear();
        sessionStorage.clear();
      });
    }
    await expect(page.locator('#loginForm')).toBeVisible();
    await page.locator('#username').fill(username);
    await page.locator('#password').fill(password);
    await page.locator('#loginForm button[type="submit"]').click();

    try {
      await expect(page).toHaveURL(/\/pages\/dashboard\.html(?:[?#]|$)/, { timeout: 30_000 });
      await expect(page.locator('[data-user-role]'))
        .toContainText(new RegExp(role === 'ADMIN' ? 'Administrator|Admin' : role, 'i'));
    } catch (originalError) {
      const message = (await page.locator('#alert').textContent().catch(() => ''))?.trim() || '';
      // Password field is cleared before saving failure evidence.
      await page.locator('#password').fill('').catch(() => {});
      const folder = path.resolve('artifacts/sprint3/login-diagnostics');
      mkdirSync(folder, { recursive: true });
      const id = (testInfo?.title || role).replace(/[^A-Za-z0-9_-]/g, '_').slice(0, 110);
      const safe = {
        role,
        location: new URL(page.url()).pathname,
        loginResponses: responses,
        visibleError: message.slice(0, 350),
        dashboardReached: false
      };
      const file = path.join(folder, id + '.json');
      writeFileSync(file, JSON.stringify(safe, null, 2));
      if (testInfo) {
        await testInfo.attach('login-diagnostics.json', {
          body: Buffer.from(JSON.stringify(safe, null, 2)),
          contentType: 'application/json'
        });
        const image = await page.screenshot({ path: path.join(folder, id + '.png'), fullPage: true });
        await testInfo.attach('login-failure.png', { body: image, contentType: 'image/png' });
      }
      throw new Error(
        `${role} login did not reach dashboard. HTTP statuses: ${responses.map(x => x.endpoint + '=' + x.status).join(', ') || 'none observed'}; ` +
        `visible error: ${message.slice(0, 200) || '(none)'}; current path: ${safe.location}. ` +
        `Original assertion: ${originalError.message.split('\\n')[0]}`
      );
    }
  } finally {
    page.off('response', watch);
  }
}
