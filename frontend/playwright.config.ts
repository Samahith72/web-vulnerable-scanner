import { defineConfig, devices } from '@playwright/test';

/**
 * End-to-end tests against the packaged jar (run `mvn package` first), so they cover exactly
 * what ships: the built SPA, the SPA fallback and the real Content-Security-Policy.
 */
const PORT = Number(process.env.E2E_PORT ?? 18081);
const JAR = process.env.E2E_JAR ?? '../target/web-vulnerable-scanner.jar';
const MAX_SCANS = Number(process.env.E2E_MAX_SCANS ?? 50);
const DEMO_LATENCY = process.env.E2E_DEMO_LATENCY ?? '150ms';

export default defineConfig({
  testDir: './e2e',
  workers: 1,
  forbidOnly: Boolean(process.env.CI),
  retries: process.env.CI ? 1 : 0,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: `http://localhost:${PORT}`,
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    acceptDownloads: true,
  },
  webServer: {
    // A higher rate limit than production (the suites start several scans from one address), and
    // a slower demo site so the live progress view is on screen long enough to test.
    command: `java -jar ${JAR} --server.port=${PORT} --scanner.rate-limit.max-scans=${MAX_SCANS} --scanner.demo-latency=${DEMO_LATENCY}`,
    url: `http://localhost:${PORT}/actuator/health`,
    reuseExistingServer: !process.env.CI,
    timeout: 120_000,
    stdout: 'ignore',
    stderr: 'pipe',
  },
  projects: [
    {
      name: 'e2e',
      testIgnore: /screenshots\.spec\.ts/,
      use: { ...devices['Desktop Chrome'] },
    },
    {
      name: 'screenshots',
      testMatch: /screenshots\.spec\.ts/,
      use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 900 }, deviceScaleFactor: 1 },
    },
  ],
});
