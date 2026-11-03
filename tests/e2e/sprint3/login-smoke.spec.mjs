import { test, expect } from '@playwright/test';
import { signInWithDiagnostics } from './login-helper.mjs';

// These three cases ONLY authenticate and read a dashboard.
// They do not submit journal entries or make other financial mutations.
for (const role of ['ADMIN', 'MANAGER', 'ACCOUNTANT']) {
  test(`TC-S3-LOGIN-${role}-001 login and dashboard smoke`, async ({ page }, info) => {
    test.setTimeout(150_000);
    await page.addInitScript(apiOrigin => {
      window.__BIGBUCKZ_API_BASE_URL = apiOrigin;
    }, process.env.BIGBUCKZ_SPRINT3_STAGING_API_URL);
    await signInWithDiagnostics(page, role, info);
    await expect(page.locator('#dashboardError')).toBeHidden({ timeout: 30_000 });
    await expect(page.locator('#greeting')).toContainText('Welcome');
  });
}
