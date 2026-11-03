import { defineConfig } from '@playwright/test';
import base from './sprint3.playwright.config.mjs';
// Keep screenshots after login; video and traces are disabled to avoid capturing credentials.
export default defineConfig({
  ...base,
  testMatch: '**/five-line-posting.spec.mjs',
  timeout: 600_000,
  retries: 0,
  fullyParallel: false,
  workers: 1,
  reporter: [
    ['list'],
    ['html',{outputFolder:'artifacts/sprint3/five-line-html-report',open:'never'}],
    ['junit',{outputFile:'artifacts/sprint3/five-line-results.xml'}]
  ],
  use:{...base.use,video:'off',trace:'off',screenshot:'off'}
});
