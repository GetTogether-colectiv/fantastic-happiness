import { randomUUID } from 'node:crypto';
import { defineConfig, devices } from '@playwright/test';
import { APP_URL, BACKEND_PORT, FAKE_AI_PORT, FRONTEND_PORT } from './e2e/support/ports';

// A password for the throwaway database, new on every run. Workers and servers inherit it.
process.env['E2E_ADMIN_PASSWORD'] ??= `Aa1!${randomUUID()}`;

const installedBrowser = process.platform === 'win32' ? 'msedge' : undefined;

export default defineConfig({
  testDir: './e2e',
  // The tests share one database and one fake model.
  workers: 1,
  globalTimeout: 10 * 60_000,
  timeout: 90_000,
  expect: { timeout: 20_000 },
  reporter: [['list'], ['html', { open: 'never' }]],
  globalTeardown: './e2e/support/global-teardown.ts',
  use: {
    ...devices['Desktop Chrome'],
    channel: process.env['E2E_BROWSER_CHANNEL'] ?? installedBrowser,
    baseURL: APP_URL,
    locale: 'en-GB',
    trace: 'retain-on-failure',
  },
  webServer: [
    {
      command: 'node e2e/support/fake-gemini.mjs',
      url: `http://localhost:${FAKE_AI_PORT}/health`,
    },
    {
      command: 'node e2e/support/backend.mjs',
      stdout: 'pipe',
      url: `http://localhost:${BACKEND_PORT}/api/events`,
      timeout: 360_000,
    },
    {
      command: `npx ng serve --port ${FRONTEND_PORT} --proxy-config e2e/support/proxy.json`,
      url: APP_URL,
      timeout: 180_000,
    },
  ],
});
