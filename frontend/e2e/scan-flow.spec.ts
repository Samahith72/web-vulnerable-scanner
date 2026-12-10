import { readFile } from 'node:fs/promises';
import { expect, expectAccessible, test } from './fixtures';

test('runs a demo scan from the dashboard through to a finding and the JSON export', async ({
  page,
  cspViolations,
}) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Dashboard' })).toBeVisible();
  await expectAccessible(page);

  // Start the scan from the dashboard; the live progress view opens.
  await page.getByRole('button', { name: 'Run demo scan' }).first().click();
  await expect(page).toHaveURL(/\/scans\/[0-9a-f-]{36}$/);
  const scanId = page.url().split('/').pop()!;
  await expect(page.getByRole('heading', { name: 'Scanning demo' })).toBeVisible();
  await expect(page.getByRole('list', { name: 'Scan phases' })).toBeVisible();
  await expectAccessible(page);

  // The result replaces the progress view when the scan finishes.
  await expect(page.getByRole('heading', { name: 'Scan of demo' })).toBeVisible({ timeout: 90_000 });
  await expect(page.getByRole('table')).toBeVisible();
  await expectAccessible(page);

  // Filter to High: only High rows remain and the filter is in the URL.
  await page.getByRole('button', { name: /^High/ }).click();
  await expect(page).toHaveURL(/severity=High/);
  const severityCells = page.getByRole('table').locator('tbody tr td:first-child');
  await expect
    .poll(async () => {
      const values = await severityCells.allTextContents();
      return values.length > 0 && values.every((s) => s.includes('High'));
    })
    .toBe(true);

  // Open a finding; its URL is shown as text, never as a link to the scanned site.
  await page.getByRole('table').locator('tbody tr').first().getByRole('link').click();
  await expect(page).toHaveURL(new RegExp(`/scans/${scanId}/findings/\\d+$`));
  await expect(page.getByText('Affected URL')).toBeVisible();
  await expect(page.locator('main a[href*="127.0.0.1"], main a[href*="/demo/"]')).toHaveCount(0);
  await expect(page.getByText(/available after (the )?scan engine upgrade/i)).toBeVisible();
  await expectAccessible(page);

  // Reloading a client-side route works (SPA fallback), then download the JSON export.
  await page.goto(`/scans/${scanId}`);
  await expect(page.getByRole('heading', { name: 'Scan of demo' })).toBeVisible();
  const downloadPromise = page.waitForEvent('download');
  await page.getByRole('link', { name: 'JSON' }).click();
  const download = await downloadPromise;
  expect(download.suggestedFilename()).toBe(`scan-${scanId}.json`);
  const json = JSON.parse(await readFile(await download.path(), 'utf8')) as {
    id: string;
    status: string;
    findings: { severity: string }[];
  };
  expect(json.id).toBe(scanId);
  expect(json.status).toBe('COMPLETED');
  expect(json.findings.some((f) => f.severity === 'High')).toBe(true);

  expect(cspViolations).toEqual([]);
});

test('every page loads under the CSP, in both themes', async ({ page, cspViolations }) => {
  for (const path of ['/', '/scans/new', '/history', '/about', '/does-not-exist']) {
    await page.goto(path);
    await expect(page.getByRole('main')).toBeVisible();
    await expectAccessible(page);
  }
  await page.getByRole('button', { name: /Switch to light mode/ }).click();
  await expect(page.locator('html')).not.toHaveClass(/dark/);
  await page.goto('/about');
  await expect(page.locator('html')).not.toHaveClass(/dark/);
  await expectAccessible(page);

  expect(cspViolations).toEqual([]);
});

test('the full profile is not available yet', async ({ page }) => {
  await page.goto('/scans/new');
  await expect(page.getByRole('radio', { name: /Full/ })).toBeDisabled();
});
