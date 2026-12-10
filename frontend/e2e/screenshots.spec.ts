import { expect, test, type Page } from '@playwright/test';

/**
 * Captures the README screenshots into docs/screenshots/: `npm run screenshots` after
 * `mvn package`. Not part of the e2e suite.
 */
const OUT = '../docs/screenshots';

async function shot(page: Page, name: string) {
  // Let charts finish their first layout.
  await page.waitForTimeout(400);
  await page.screenshot({ path: `${OUT}/${name}.png`, fullPage: true });
}

async function finishScan(page: Page, id: string) {
  await expect
    .poll(
      async () => ((await (await page.request.get(`/api/scans/${id}`)).json()) as { status: string }).status,
      { timeout: 90_000 },
    )
    .toBe('COMPLETED');
}

test('captures every page', async ({ page }) => {
  test.setTimeout(300_000);

  // A few finished scans so the trend line has points.
  for (let i = 0; i < 3; i++) {
    const res = await page.request.post('/api/scans', { data: { targetName: 'demo' } });
    await finishScan(page, ((await res.json()) as { id: string }).id);
  }

  // Live progress, captured right after starting from the new-scan page.
  await page.goto('/scans/new');
  await expect(page.getByText('Built-in deliberately vulnerable demo site')).toBeVisible();
  await shot(page, 'new-scan');
  await page.getByRole('button', { name: 'Start scan' }).click();
  await expect(page.getByRole('heading', { name: 'Scanning demo' })).toBeVisible();
  // Wait until a few findings have arrived so the live view has something to show.
  await expect(
    page.getByRole('list', { name: 'Findings so far' }).getByRole('listitem').nth(2),
  ).toBeVisible();
  await page.screenshot({ path: `${OUT}/scan-progress.png`, fullPage: true });
  const scanId = page.url().split('/').pop()!;

  await expect(page.getByRole('heading', { name: 'Scan of demo' })).toBeVisible({ timeout: 90_000 });
  await shot(page, 'scan-detail');

  await page.goto('/');
  await expect(page.getByText('Latest scan by severity')).toBeVisible();
  await shot(page, 'dashboard');

  await page.goto(`/scans/${scanId}?severity=High`);
  await page.getByRole('table').locator('tbody tr').first().getByRole('link').click();
  await expect(page.getByText('Affected URL')).toBeVisible();
  await shot(page, 'finding-detail');

  await page.goto('/history');
  await expect(page.getByRole('table')).toBeVisible();
  await shot(page, 'history');

  await page.goto('/about');
  await expect(page.getByText('Safety model')).toBeVisible();
  await shot(page, 'about');

  await page.getByRole('button', { name: /Switch to light mode/ }).click();
  await page.goto('/');
  await expect(page.getByText('Latest scan by severity')).toBeVisible();
  await shot(page, 'dashboard-light');

  // Small screens: the sidebar becomes a top bar.
  await page.getByRole('button', { name: /Switch to dark mode/ }).click();
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto(`/scans/${scanId}`);
  await expect(page.getByRole('heading', { name: 'Scan of demo' })).toBeVisible();
  await page.screenshot({ path: `${OUT}/scan-detail-mobile.png` });
});
