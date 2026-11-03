import { defineConfig } from '@playwright/test';
import base from './sprint3.playwright.config.mjs';
// No video or Playwright trace: both can capture the login password and session tokens.
export default defineConfig({
  ...base,
  testMatch: '**/journal-line-diagnostic.spec.mjs',
  timeout: 240_000,
  retries: 0,
  use: {...base.use, video:'off', trace:'off', screenshot:'off'}
});
