import AxeBuilder from '@axe-core/playwright';
import { test as base, expect, type Page } from '@playwright/test';

/**
 * Every test page records CSP violations two ways: the browser's console errors ("Refused to
 * load/apply/execute ... Content Security Policy") and securitypolicyviolation events. The
 * listener is added by Playwright through the DevTools protocol, not as an inline script, so
 * the CSP itself does not block it.
 */
export const test = base.extend<{ cspViolations: string[] }>({
  cspViolations: async ({ page }, use) => {
    const violations: string[] = [];
    page.on('console', (message) => {
      const text = message.text();
      if (message.type() === 'error' && /Content Security Policy|Refused to/i.test(text))
        violations.push(text);
    });
    await page.exposeFunction('__reportCspViolation', (text: string) => {
      violations.push(text);
    });
    await page.addInitScript(() => {
      document.addEventListener('securitypolicyviolation', (e) => {
        const report = (window as unknown as { __reportCspViolation: (t: string) => void })
          .__reportCspViolation;
        report(`${e.violatedDirective} blocked ${e.blockedURI}`);
      });
    });
    await use(violations);
    expect(violations, 'CSP violations').toEqual([]);
  },
});

export { expect };

/** Fails on serious or critical WCAG 2 A/AA issues. */
export async function expectAccessible(page: Page) {
  const results = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  const serious = results.violations
    .filter((v) => v.impact === 'serious' || v.impact === 'critical')
    .flatMap((v) => v.nodes.map((n) => `${v.id}: ${n.html}\n  ${n.failureSummary ?? v.help}`));
  expect(serious, 'accessibility violations').toEqual([]);
}
