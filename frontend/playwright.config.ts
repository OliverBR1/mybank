import { defineConfig, devices } from '@playwright/test';

/** Needs the local environment, the services and the gateway running. */
export default defineConfig({
  testDir: 'e2e',
  // The account and the e-mails arrive through events.
  timeout: 90_000,
  expect: { timeout: 20_000 },
  reporter: 'list',
  use: {
    ...devices['Desktop Chrome'],
    baseURL: 'http://localhost:8080',
    locale: 'pt-BR',
    trace: 'retain-on-failure',
  },
});
