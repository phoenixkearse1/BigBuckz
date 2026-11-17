import { test, expect } from '@playwright/test';
import { captureStep } from '../helpers/evidence.mjs';

const roles = [
  { role: 'ADMIN', username: process.env.BIGBUCKZ_E2E_ADMIN_USERNAME, password: process.env.BIGBUCKZ_E2E_ADMIN_PASSWORD },
  { role: 'MANAGER', username: process.env.BIGBUCKZ_E2E_MANAGER_USERNAME, password: process.env.BIGBUCKZ_E2E_MANAGER_PASSWORD },
  { role: 'ACCOUNTANT', username: process.env.BIGBUCKZ_E2E_ACCOUNTANT_USERNAME, password: process.env.BIGBUCKZ_E2E_ACCOUNTANT_PASSWORD }
];
const capture = captureStep;

async function signIn(page, info, role) {
  // Fail clearly rather than silently marking missing role evidence as passed.
  expect(role.username, `${role.role} username secret is required`).toBeTruthy();
  expect(role.password, `${role.role} password secret is required`).toBeTruthy();
  await page.goto('/index.html');
  await capture(page, info, 1, 'sign_in_page');
  await page.locator('#username').fill(role.username);
  await page.locator('#password').fill(role.password);
  // No screenshot of the login form after credentials are entered.
  const authResponses = [];
  const watch = response => {
    const pathname = new URL(response.url()).pathname;
    if (pathname === '/api/auth/login' || pathname === '/api/auth/csrf') {
      authResponses.push({ endpoint: pathname, status: response.status() });
    }
  };
  page.on('response', watch);
  await page.locator('#loginForm button[type="submit"]').click();
  try {
    await expect(page).toHaveURL(/dashboard\.html/, { timeout: 45000 });
  } catch {
    // Diagnostics are metadata only; never log or capture the password, cookies, token or POST body.
    const visible = (await page.locator('#alert').textContent().catch(() => '') || '').trim();
    const safeVisible = visible.replaceAll(role.password, '[REDACTED]')
      .replaceAll(role.username, '[REDACTED]').slice(0, 180);
    throw new Error(role.role + ' login did not reach dashboard; HTTP status: ' +
      JSON.stringify(authResponses) + '; visible error: ' + safeVisible +
      '; current path: ' + new URL(page.url()).pathname);
  } finally {
    page.off('response', watch);
  }
  await capture(page, info, 3, 'signed_in_dashboard');
}

for (const role of roles) {
  test(`TC-ROLE-${role.role}-001 account list and search permitted`, async ({ page }, info) => {
    await signIn(page, info, role);
    await page.goto('/pages/accounts.html');
    await expect.poll(() => page.locator('#accountsBody tr.account-row').count(), { timeout: 30000 }).toBeGreaterThanOrEqual(43);
    await capture(page, info, 4, 'chart_of_accounts_loaded');
    await page.locator('#accountSearch').fill('Cash');
    await expect(page.locator('#accountsBody tr.account-row')).toHaveCount(1);
    await capture(page, info, 5, 'account_search_result');
    await page.locator('#clearFilters').click();
    await expect.poll(() => page.locator('#accountsBody tr.account-row').count()).toBeGreaterThanOrEqual(43);
    await capture(page, info, 6, 'filters_cleared');
  });

  test(`TC-ROLE-${role.role}-002 account maintenance permissions`, async ({ page }, info) => {
    await signIn(page, info, role);
    await page.goto('/pages/accounts.html');
    await expect.poll(() => page.locator('#accountsBody tr.account-row').count(), { timeout: 30000 }).toBeGreaterThanOrEqual(43);
    await capture(page, info, 4, 'account_list_permissions');
    const addAccount = page.getByRole('link', { name: 'Add Account' });
    const editLinks = page.locator('#accountsBody a.btn-edit');

    if (role.role === 'ADMIN') {
      await expect(addAccount).toBeVisible();
      expect(await editLinks.count()).toBeGreaterThan(0);
      await capture(page, info, 5, 'admin_create_and_edit_available');
      await addAccount.click();
      await expect(page.locator('#accountForm input[name="accountNumber"]')).toBeEnabled();
      await capture(page, info, 6, 'admin_create_form_enabled');
    } else {
      // Non-admin users see no usable Add Account or Edit links.
      // The Add Account control is hidden by the role-specific layout,
      // whereas Edit uses a visibly disabled span for each account.
      await expect(addAccount).toBeHidden();
      await expect(editLinks).toHaveCount(0);
      const disabledEdits = page.locator('#accountsBody .role-disabled[aria-disabled="true"]');
      await expect(disabledEdits).toHaveCount(await page.locator('#accountsBody tr.account-row').count());
      await capture(page, info, 5, 'create_and_edit_visibly_disabled');
      // Users may type a direct URL: verify the form disables account writes.
      await page.goto('/pages/account-form.html');
      await expect(page.locator('#saveAccount')).toBeDisabled();
      await expect(page.locator('#alert')).toContainText('Only Administrators');
      await capture(page, info, 6, 'direct_url_write_access_blocked');
    }
  });
}
