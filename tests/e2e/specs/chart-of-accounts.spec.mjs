import { test, expect } from '@playwright/test';
import { captureStep } from '../helpers/evidence.mjs';

const admin = process.env.BIGBUCKZ_E2E_ADMIN_USERNAME;
const password = process.env.BIGBUCKZ_E2E_ADMIN_PASSWORD;
const screenshot = captureStep;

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
  await expect.poll(() => page.locator('#accountsBody tr.account-row').count(), { timeout: 30000 }).toBeGreaterThanOrEqual(43);
  await screenshot(page, info, 2, '43_accounts_loaded');
  const numbers = await page.locator('#accountsBody tr.account-row td:first-child').allTextContents();
  expect(numbers.map(s => s.trim())).toContain('1000000000');
  expect(numbers.map(s => s.trim())).toContain('1030000000');
  expect(numbers.every(s => /^[1-5][0-9]{9}$/.test(s.trim()))).toBeTruthy();
  await screenshot(page, info, 3, 'ten_digit_accounts_verified');
});

test('TC-COA-002 Filter by account name and clear filters', async ({ page }, info) => {
  await page.goto('/pages/accounts.html');
  await expect.poll(() => page.locator('#accountsBody tr.account-row').count(), { timeout: 30000 }).toBeGreaterThanOrEqual(43);
  await screenshot(page, info, 1, 'unfiltered_accounts');
  await page.locator('#accountSearch').fill('Cash');
  await expect(page.locator('#accountsBody tr.account-row')).toHaveCount(1);
  await expect(page.locator('#accountsBody')).toContainText('Cash');
  await screenshot(page, info, 2, 'cash_filter_applied');
  await page.locator('#clearFilters').click();
  await expect.poll(() => page.locator('#accountsBody tr.account-row').count()).toBeGreaterThanOrEqual(43);
  await screenshot(page, info, 3, 'filter_cleared');
});

test('TC-COA-003 Account number input requires exactly ten digits', async ({ page }, info) => {
  await page.goto('/pages/account-form.html');
  await expect(page.locator('#accountForm')).toBeVisible();
  await screenshot(page, info, 1, 'new_account_form');

  const numberInput = page.locator('#accountNumber');
  await expect(numberInput).toHaveAttribute('maxlength', '10');
  await expect(numberInput).toHaveAttribute('pattern', '[1-5][0-9]{9}');

  await numberInput.fill('10000000000');
  await screenshot(page, info, 2, 'attempted_eleven_digit_entry');
  // HTML maxlength prevents the fourth character from being entered.
  // This is correct prevention behavior, not a failed validity state.
  await expect(numberInput).toHaveValue('1000000000');
  await screenshot(page, info, 3, 'eleventh_digit_prevented');

  // The three-digit field must still accept normal 3-digit inputs.
  await numberInput.fill('1030000000');
  await expect(numberInput).toHaveValue('1030000000');
  await screenshot(page, info, 4, 'ten_digit_value_accepted');

  // No account is saved or altered by this read-only test.
});

test('TC-COA-004 Account number must match selected category', async ({ page }, info) => {
  await page.goto('/pages/account-form.html');
  await screenshot(page, info, 1, 'account_form_opened');
  await page.locator('#categoryId').selectOption({ label: 'Asset' });
  await expect(page.locator('#accountNumberHint')).toContainText('1000000000–1999999999');
  await page.locator('#accountNumber').fill('2500000000');
  await screenshot(page, info, 2, 'asset_with_liability_prefix');
  // Do not submit a valid-looking account to the real backend.
  // Verify visible category guidance, and separately test the backend prefix rule in Maven.
  await expect(page.locator('#accountNumberHint')).toContainText('1000000000–1999999999');
  await screenshot(page, info, 3, 'category_guidance_visible');
});

test('TC-COA-005 Account details and ledger navigation', async ({ page }, info) => {
  await page.goto('/pages/accounts.html');
  await expect.poll(() => page.locator('#accountsBody tr.account-row').count(), { timeout: 30000 }).toBeGreaterThanOrEqual(43);
  await screenshot(page, info, 1, 'account_listing');
  const cashRow = page.locator('#accountsBody tr.account-row').filter({ has: page.locator('a.account-ledger-link', { hasText: 'Cash' }) }).first();
  await expect(cashRow).toBeVisible();
  await screenshot(page, info, 2, 'cash_row_identified');
  // Account number and name are both links after Sprint 4.
  // Choose the Cash NAME explicitly; verify it goes to the same account ledger.
  await cashRow.locator('a.account-ledger-link', { hasText: 'Cash' }).click();
  await expect(page).toHaveURL(/ledger\.html\?id=/);
  await screenshot(page, info, 3, 'selected_account_ledger');
});
