import { test, expect } from '@playwright/test';
import { captureStep, signIn } from '../helpers/evidence.mjs';

// A write-based test must never retry automatically against shared live data.
test.describe.configure({ retries: 0 });

test('TC-COA-006 Create, validate, edit, audit, deactivate and reactivate one controlled account', async ({ page }, info) => {
  test.skip(process.env.BIGBUCKZ_E2E_LIVE_MUTATIONS !== 'YES', 'Live mutations require explicit manual opt-in.');
  test.setTimeout(180_000);

  const name = 'Office Technology Supplies';
  const originalDescription = 'Unused office technology supplies such as printer consumables and cables.';
  const editedDescription = 'Unused office technology supplies, printer consumables, cables and adapters.';
  const user = process.env.BIGBUCKZ_E2E_ADMIN_USERNAME;
  const password = process.env.BIGBUCKZ_E2E_ADMIN_PASSWORD;
  let accountId = null;
  let active = false;
  let step = 0;
  const shot = async label => captureStep(page, info, ++step, label);

  try {
    await signIn(page, user, password);
    await shot('Admin_logged_in');

    await page.goto('/pages/accounts.html');
    await expect(page.locator('#accountsBody tr.account-row').first()).toBeVisible();
    await shot('Chart_before_test');

    const existing = page.locator('#accountsBody tr.account-row')
      .filter({ has: page.locator('td a.account-ledger-link', { hasText: name }) });
    const existingCount = await existing.count();
    if (existingCount > 1) throw new Error('Multiple matching test accounts; refusing live writes.');

    if (existingCount === 1) {
      // A previous failed run can leave the account inactive. Only reuse the
      // exact known fixture, never an arbitrary account with a similar name.
      const row = existing.first();
      await expect(row.locator('td').first()).toHaveText('116');
      await expect(row).toContainText('INACTIVE');
      await row.getByRole('link', { name: 'Details' }).click();
      await expect(page.locator('#detailAccountName')).toHaveText(name);
      await expect(page.locator('#detailDescription')).toHaveText(originalDescription);
      await expect(page.locator('#detailBalance')).toHaveText('$0.00');
      await expect(page.locator('#detailCreatedBy')).toContainText(user);
      accountId = new URL(page.url()).searchParams.get('id');
      await shot('Previous_test_account_confirmed_inactive');
      await page.locator('#reactivateAccount').click();
      await expect(page.locator('#detailStatus')).toHaveText('ACTIVE');
      active = true;
      await shot('Existing_test_account_reactivated_for_retest');
    } else {
      const existingNumbers = new Set(
        (await page.locator('#accountsBody tr.account-row td:first-child').allTextContents())
          .map(n => Number(n.trim()))
      );
      const number = [116, 117, 118, 119, 122, 123, 124, 125, 126, 127].find(n => !existingNumbers.has(n));
      if (!number) throw new Error('No reserved test number available; stopped without changing accounts.');

      await page.goto('/pages/account-form.html');
      await expect(page.locator('#accountForm')).toBeVisible();
      await shot('Blank_create_account_form');
      await page.locator('#accountName').fill(name);
      await page.locator('#categoryId').selectOption({ label: 'Asset' });
      await expect(page.locator('#subcategoryId option')).not.toHaveCount(1);
      await page.locator('#subcategoryId').selectOption({ label: 'Current Assets' });
      await page.locator('#accountNumber').fill('250');
      await page.locator('#displayOrder').fill('15');
      await page.locator('#accountDescription').fill(originalDescription);
      await shot('Invalid_asset_prefix_250_entered');
      await page.locator('#saveAccount').click();
      await expect(page.locator('#alert')).toContainText('must start with 1');
      await shot('Wrong_category_prefix_rejected');
      await page.locator('#accountNumber').fill(String(number));
      await shot('Correct_asset_prefix_entered');
      await page.locator('#saveAccount').click();
      await expect(page).toHaveURL(/account-details\\.html\\?id=/, { timeout: 30000 });
      accountId = new URL(page.url()).searchParams.get('id');
      if (!/^\\d+$/.test(accountId ?? '')) throw new Error('Created account did not return a valid account ID.');
      active = true;
      await expect(page.locator('#detailAccountName')).toHaveText(name);
      await expect(page.locator('#detailAccountNumber')).toHaveText(String(number));
      await shot('Created_account_details');
      await expect(page.locator('#eventsBody')).toContainText('CREATE');
      await shot('Creation_audit_history');
    }

    await page.locator('#editAccountLink').click();
    await expect(page.locator('#accountForm')).toBeVisible();
    await expect(page.locator('#accountName')).toHaveValue(name, { timeout: 30000 });
    await expect(page.locator('#accountNumber')).toHaveValue('116');
    await expect(page.locator('#categoryId')).toHaveValue('1');
    await expect(page.locator('#subcategoryId')).toHaveValue('1');
    await shot('Existing_account_edit_form');
    await page.locator('#accountDescription').fill(editedDescription);
    await page.locator('#displayOrder').fill('16');
    await shot('Edited_account_values_entered');
    await page.locator('#saveAccount').click();
    await expect(page).toHaveURL(/account-details\.html\?id=/);
    await expect(page.locator('#detailDescription')).toHaveText(editedDescription);
    await expect(page.locator('#detailDisplayOrder')).toHaveText('16');
    await shot('Updated_account_verified');
    await expect(page.locator('#eventsBody')).toContainText('UPDATE');
    await shot('Update_audit_history');

    page.once('dialog', dialog => dialog.accept());
    await page.locator('#deactivateAccount').click();
    await expect(page.locator('#detailStatus')).toHaveText('INACTIVE');
    active = false;
    await shot('Deactivation_confirmed');
    await expect(page.locator('#eventsBody')).toContainText('DEACTIVATE');
    await shot('Deactivation_audit_history');

    await page.locator('#reactivateAccount').click();
    await expect(page.locator('#detailStatus')).toHaveText('ACTIVE');
    active = true;
    await shot('Reactivation_confirmed');
    await expect(page.locator('#eventsBody')).toContainText('REACTIVATE');
    await shot('Reactivation_audit_history');
  } finally {
    // Leave test account deactivated (not deleted) so audit evidence survives.
    // Never touch any other account. Failed cleanup must be visible in CI.
    if (accountId && active) {
      try {
        await page.goto(`/pages/account-details.html?id=${accountId}`);
        await expect(page.locator('#detailAccountName')).toHaveText(name);
        if (await page.locator('#detailStatus').textContent() === 'ACTIVE') {
          page.once('dialog', dialog => dialog.accept());
          await page.locator('#deactivateAccount').click();
          await expect(page.locator('#detailStatus')).toHaveText('INACTIVE');
        }
        await shot('Final_cleanup_inactive');
      } catch (error) {
        throw new Error(`Cleanup failed for test account ID ${accountId}. Manually deactivate it. ${error.message}`);
      }
    }
  }
});
