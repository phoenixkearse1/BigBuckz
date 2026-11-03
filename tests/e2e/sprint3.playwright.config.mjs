import { defineConfig } from '@playwright/test';
export default defineConfig({
  testDir: './sprint3',
  testMatch: '**/*.spec.mjs',
  timeout: 90_000,
  expect: { timeout: 20_000 },
  retries: 0, // Never replay financial mutations against shared data.
  fullyParallel: false,
  workers: 1,
  reporter: [
    ['list'],
    ['html', { outputFolder: 'artifacts/sprint3/html-report', open: 'never' }],
    ['junit', { outputFile: 'artifacts/sprint3/results.xml' }],
    ['json', { outputFile: 'artifacts/sprint3/results.json' }]
  ],
  outputDir: 'artifacts/sprint3/test-results',
  use: {
    baseURL: process.env.BIGBUCKZ_SPRINT3_STAGING_URL || 'http://127.0.0.1:9999',
    viewport: { width: 1440, height: 900 },
    actionTimeout: 20_000,
    navigationTimeout: 30_000,
    screenshot: 'on',
    video: 'on',
    trace: 'on'
  },
  projects: [{ name: 'sprint3-chromium', use: { browserName: 'chromium' } }]
});
