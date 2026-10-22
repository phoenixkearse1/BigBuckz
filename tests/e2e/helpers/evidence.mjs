import fs from 'node:fs';
import path from 'node:path';

export async function captureStep(page, info, number, label) {
  const match = info.title.match(/TC-[A-Z]+(?:-[A-Z]+)*-\d+/);
  const testId = match?.[0] ?? 'UNNUMBERED';
  const friendly = info.title.replace(/^.*?\bTC-[A-Z]+(?:-[A-Z]+)*-\d+\s*/, '').replace(/[^A-Za-z0-9]+/g, '_').replace(/^_|_$/g, '');
  const folder = path.resolve('artifacts/evidence', `${testId}_${friendly}`);
  fs.mkdirSync(folder, { recursive: true });
  const name = `${String(number).padStart(2, '0')}_${label}.png`;
  const data = await page.screenshot({ path: path.join(folder, name), fullPage: true, animations: 'disabled' });
  await info.attach(name, { body: data, contentType: 'image/png' });
}

export async function signIn(page, username, password) {
  if (!username || !password) throw new Error('Role credentials missing in GitHub Actions secrets.');
  await page.goto('/index.html');
  await page.locator('#username').fill(username);
  await page.locator('#password').fill(password);
  await page.locator('#loginForm button[type="submit"]').click();
  await page.waitForURL(/dashboard\.html/, { timeout: 30000 });
}
