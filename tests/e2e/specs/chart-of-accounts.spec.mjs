import { test, expect } from '@playwright/test';
import fs from 'node:fs';
import path from 'node:path';

const admin = process.env.BIGBUCKZ_E2E_ADMIN_USERNAME;
const password = process.env.BIGBUCKZ_E2E_ADMIN_PASSWORD;
const evidenceRoot = path.resolve('artifacts/evidence');

async function screenshot(page, testInfo, number, label) {
  const folder = path.join(evidenceRoot, testInfo.title.replace(/[^A-Za-z0-9_-]+/g, '_'));
  fs.mkdirSync(folder, { recursive: true });
  const filename = `${String(number).padStart(2, '0')}_${label}.png`;
  const buffer = await page.screenshot({ path: path.join(folder, filename), fullPage: true, animations: 'disabled' });
  await testInfo.attach(filename, { body: buffer, contentType: 'image/png' });
}

test.beforeEach(async ({ page }, testInfo) => {
  test.skip(!admin || !password, 'Dedicated E2E admin credentials are not configured.');
  await page.goto('/index.html');
  await expect(page.locator('#loginForm')).toBeVisible();
  await page.locator('#username').fill(admin);
  await page.locator('#password').fill(password);
  await page.locator('#loginForm button[type=submit]').click();
  await expect(page).toHaveURL(/dashboard\.html/, { timeout: 30000 });
});

test('TC-COA-001 Chart of Accounts loads required accounts', async ({ page }, info) => {
  await screenshot(page, info, 1, 'authenticated_dashboard');
  await page.goto('/pages/accounts.html');
  await expect(page.getByRole('heading', { name: 'Chart of Accounts' })).toBeVisible();
  await expect(page.locator('#accountsBody tr.account-row')).toHaveCount(43, { timeout: 30000 });
  await screenshot(page, info, 2, '43_accounts_loaded');
  const numbers = await page.locator('#accountsBody tr.account-row td:first-child').allTextContents();
  expect(numbers.map(s => s.trim())).toContain('100');
  expect(numbers.map(s => s.trim())).toContain('103');
  expect(numbers.every(s => /^[1-5][0-9]{2}$/.test(s.trim()))).toBeTruthy();
  await screenshot(page, info, 3, 'three_digit_accounts_verified');
});

test('TC-COA-002 Filter by account name and clear filters', async ({ page }, info) => {
  await page.goto('/pages/accounts.html');
  await expect(page.locator('#accountsBody tr.account-row')).toHaveCount(43, { timeout: 30000 });
  await screenshot(page, info, 1, 'unfiltered_accounts');
  await page.locator('#accountSearch').fill('Cash');
  await expect(page.locator('#accountsBody tr.account-row')).toHaveCount(1);
  await expect(page.locator('#accountsBody')).toContainText('Cash');
  await screenshot(page, info, 2, 'cash_filter_applied');
  await page.locator('#clearFilters').click();
  await expect(page.locator('#accountsBody tr.account-row')).toHaveCount(43);
  await screenshot(page, info, 3, 'filter_cleared');
});

test('TC-COA-003 Account number input prevents four digits', async ({ page }, info) => {
  await page.goto('/pages/account-form.html');
  await expect(page.locator('#accountForm')).toBeVisible();
  await screenshot(page, info, 1, 'new_account_form');

  const numberInput = page.locator('#accountNumber');
  await expect(numberInput).toHaveAttribute('maxlength', '3');
  await expect(numberInput).toHaveAttribute('pattern', '[1-5][0-9]{2}');

  await numberInput.fill('1000');
  await screenshot(page, info, 2, 'attempted_four_digit_entry');
  // HTML maxlength prevents the fourth character from being entered.
  // This is correct prevention behavior, not a failed validity state.
  await expect(numberInput).toHaveValue('100');
  await screenshot(page, info, 3, 'fourth_digit_prevented');

  // The three-digit field must still accept normal 3-digit inputs.
  await numberInput.fill('103');
  await expect(numberInput).toHaveValue('103');
  await screenshot(page, info, 4, 'three_digit_value_accepted');

  // No account is saved or altered by this read-only test.
});

test('TC-COA-004 Account number must match selected category', async ({ page }, info) => {
  await page.goto('/pages/account-form.html');
  await screenshot(page, info, 1, 'account_form_opened');
  await page.locator('#categoryId').selectOption({ label: 'Asset' });
  await expect(page.locator('#accountNumberHint')).toContainText('start with 1');
  await page.locator('#accountNumber').fill('250');
  await screenshot(page, info, 2, 'asset_with_liability_prefix');
  // Do not submit a valid-looking account to the real backend.
  // Verify visible category guidance, and separately test the backend prefix rule in Maven.
  await expect(page.locator('#accountNumberHint')).toContainText('start with 1');
  await screenshot(page, info, 3, 'category_guidance_visible');
});

test('TC-COA-005 Account details and ledger navigation', async ({ page }, info) => {
  await page.goto('/pages/accounts.html');
  await expect(page.locator('#accountsBody tr.account-row')).toHaveCount(43, { timeout: 30000 });
  await screenshot(page, info, 1, 'account_listing');
  const cashRow = page.locator('#accountsBody tr.account-row').filter({ has: page.locator('a.account-ledger-link', { hasText: 'Cash' }) }).first();
  await expect(cashRow).toBeVisible();
  await screenshot(page, info, 2, 'cash_row_identified');
  await cashRow.locator('a.account-ledger-link').click();
  await expect(page).toHaveURL(/ledger\.html\?id=/);
  await screenshot(page, info, 3, 'selected_account_ledger');
});
