import { test, expect } from '@playwright/test';
import fs from 'node:fs';
import path from 'node:path';

const roles = [
  { role: 'ADMIN', username: process.env.BIGBUCKZ_E2E_ADMIN_USERNAME, password: process.env.BIGBUCKZ_E2E_ADMIN_PASSWORD },
  { role: 'MANAGER', username: process.env.BIGBUCKZ_E2E_MANAGER_USERNAME, password: process.env.BIGBUCKZ_E2E_MANAGER_PASSWORD },
  { role: 'ACCOUNTANT', username: process.env.BIGBUCKZ_E2E_ACCOUNTANT_USERNAME, password: process.env.BIGBUCKZ_E2E_ACCOUNTANT_PASSWORD }
];
const evidenceRoot = path.resolve('artifacts/evidence');

async function capture(page, info, step, label) {
  const dir = path.join(evidenceRoot, info.title.replace(/[^A-Za-z0-9_-]+/g, '_'));
  fs.mkdirSync(dir, { recursive: true });
  const name = `${String(step).padStart(2, '0')}_${label}.png`;
  const buffer = await page.screenshot({ path: path.join(dir, name), fullPage: true, animations: 'disabled' });
  await info.attach(name, { body: buffer, contentType: 'image/png' });
}

async function signIn(page, info, role) {
  // Fail clearly rather than silently marking missing role evidence as passed.
  expect(role.username, `${role.role} username secret is required`).toBeTruthy();
  expect(role.password, `${role.role} password secret is required`).toBeTruthy();
  await page.goto('/index.html');
  await capture(page, info, 1, 'sign_in_page');
  await page.locator('#username').fill(role.username);
  await page.locator('#password').fill(role.password);
  await capture(page, info, 2, 'credentials_entered_password_masked');
  await page.locator('#loginForm button[type="submit"]').click();
  await expect(page).toHaveURL(/dashboard\.html/, { timeout: 30000 });
  await capture(page, info, 3, 'signed_in_dashboard');
}

for (const role of roles) {
  test(`TC-ROLE-${role.role}-001 account list and search permitted`, async ({ page }, info) => {
    await signIn(page, info, role);
    await page.goto('/pages/accounts.html');
    await expect(page.locator('#accountsBody tr.account-row')).toHaveCount(43, { timeout: 30000 });
    await capture(page, info, 4, 'chart_of_accounts_loaded');
    await page.locator('#accountSearch').fill('Cash');
    await expect(page.locator('#accountsBody tr.account-row')).toHaveCount(1);
    await capture(page, info, 5, 'account_search_result');
    await page.locator('#clearFilters').click();
    await expect(page.locator('#accountsBody tr.account-row')).toHaveCount(43);
    await capture(page, info, 6, 'filters_cleared');
  });

  test(`TC-ROLE-${role.role}-002 account maintenance permissions`, async ({ page }, info) => {
    await signIn(page, info, role);
    await page.goto('/pages/accounts.html');
    await expect(page.locator('#accountsBody tr.account-row')).toHaveCount(43, { timeout: 30000 });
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
      await expect(addAccount).toBeHidden();
      await expect(editLinks).toHaveCount(0);
      await capture(page, info, 5, 'create_and_edit_not_available');
      // Users may type a direct URL: verify the form disables account writes.
      await page.goto('/pages/account-form.html');
      await expect(page.locator('#saveAccount')).toBeDisabled();
      await expect(page.locator('#alert')).toContainText('Only Administrators');
      await capture(page, info, 6, 'direct_url_write_access_blocked');
    }
  });
}
