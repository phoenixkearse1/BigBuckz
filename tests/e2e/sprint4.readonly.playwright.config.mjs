import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: './sprint4',
  testMatch: '**/readonly.spec.mjs',
  timeout: 90_000,
  expect: { timeout: 25_000 },
  retries: 0,
  fullyParallel: false,
  workers: 1,
  reporter: [
    ['list'],
    ['html', { outputFolder: 'artifacts/sprint4/html-report', open: 'never' }],
    ['junit', { outputFile: 'artifacts/sprint4/results.xml' }],
    ['json', { outputFile: 'artifacts/sprint4/results.json' }]
  ],
  outputDir: 'artifacts/sprint4/test-results',
  use: {
    baseURL: process.env.BIGBUCKZ_SPRINT4_FRONTEND_URL || 'http://127.0.0.1:9999',
    viewport: { width: 1440, height: 900 },
    actionTimeout: 20_000,
    navigationTimeout: 40_000,
    screenshot: 'off', // Custom screenshot capture excludes login failures and passwords.
    trace: 'off', // Avoid recording credentials in authentication traces.
    video: 'off' // Avoid retaining password entry frames.
  },
  projects: [{ name: 'sprint4-chromium', use: { browserName: 'chromium' } }]
});
