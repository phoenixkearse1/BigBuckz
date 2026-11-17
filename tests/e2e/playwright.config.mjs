import { defineConfig } from '@playwright/test';

const baseURL = process.env.BIGBUCKZ_E2E_URL || 'https://bigbuckz-frontend.onrender.com';
export default defineConfig({
  testDir: './specs',
  timeout: 60_000,
  expect: { timeout: 15_000 },
  retries: process.env.CI ? 1 : 0,
  workers: 1,
  reporter: [
    ['list'],
    ['html', { outputFolder: 'artifacts/html-report', open: 'never' }],
    ['junit', { outputFile: 'artifacts/results.xml' }]
  ],
  outputDir: 'artifacts/test-results',
  use: {
    baseURL,
    viewport: { width: 1440, height: 900 },
    screenshot: 'off',
    trace: 'off', // Do not retain authentication input events.
    video: 'off' // Do not record sign-in credentials.
  },
  projects: [{ name: 'chromium', use: { browserName: 'chromium' } }]
});
