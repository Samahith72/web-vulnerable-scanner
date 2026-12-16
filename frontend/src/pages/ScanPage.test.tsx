import { screen, waitFor, within } from '@testing-library/react';
import { delay, http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { formatCompactDateTime, formatDateTime } from '../lib/format';
import { completedScan, FINDINGS, runningScan, XSS_PAYLOAD } from '../test/fixtures';
import { renderRoute } from '../test/render';
import { db, server } from '../test/server';

const ID = completedScan().id;

describe('Scan page', () => {
  it('shows live progress while running', async () => {
    db.scans.set(ID, runningScan());
    db.liveFindings.set(ID, [FINDINGS[1]!]);

    renderRoute(`/scans/${ID}`);

    expect(await screen.findByRole('heading', { name: 'Scanning demo' })).toBeInTheDocument();
    expect(screen.getByText('Pages crawled')).toBeInTheDocument();
    const list = await screen.findByRole('list', { name: 'Findings so far' });
    expect(await within(list).findByText('Reflected XSS')).toBeInTheDocument();
  });

  it('shows the result with filters, exports and findings', async () => {
    db.scans.set(ID, completedScan());

    const { user, router } = renderRoute(`/scans/${ID}`);

    expect(await screen.findByRole('heading', { name: 'Scan of demo' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /JSON/ })).toHaveAttribute('download', `scan-${ID}.json`);
    expect(screen.getByRole('link', { name: /HTML report/ })).toHaveAttribute(
      'href',
      `/api/scans/${ID}/report`,
    );
    const table = await screen.findByRole('table');
    expect(within(table).getAllByRole('row')).toHaveLength(1 + FINDINGS.length);

    await user.click(screen.getByRole('button', { name: /^High/ }));

    await waitFor(() => {
      expect(within(screen.getByRole('table')).getAllByRole('row')).toHaveLength(2);
    });
    expect(screen.getByRole('button', { name: /^High/ })).toHaveAttribute('aria-pressed', 'true');
    expect(router.state.location.search).toContain('severity=High');
  });

  it('shows the finish time in a compact form with the full time on hover', async () => {
    const scan = completedScan();
    db.scans.set(ID, scan);

    renderRoute(`/scans/${ID}`);

    await screen.findByRole('heading', { name: 'Scan of demo' });
    const finished = document.querySelector(`time[datetime="${scan.finishedAt}"]`);
    expect(finished).not.toBeNull();
    expect(finished).toHaveTextContent(formatCompactDateTime(scan.finishedAt));
    expect(finished?.textContent).not.toMatch(/\b20\d\d\b/);
    expect(finished).toHaveAttribute('title', formatDateTime(scan.finishedAt));
  });

  it('fetches the final findings when the scan finishes, not the list cached while running', async () => {
    // As on the real server, the findings endpoint only has everything once the scan is done.
    let finished = false;
    let completedServed = false;
    server.use(
      http.get('/api/scans/:id', async () => {
        if (!finished) return HttpResponse.json(runningScan());
        // Live polls that race this response still see the partial list, as on a real server.
        await delay(300);
        completedServed = true;
        return HttpResponse.json(completedScan());
      }),
      http.get('/api/scans/:id/findings', () => HttpResponse.json(completedServed ? FINDINGS : [])),
    );

    renderRoute(`/scans/${ID}`);
    expect(await screen.findByRole('heading', { name: 'Scanning demo' })).toBeInTheDocument();
    finished = true;

    expect(
      await screen.findByRole('heading', { name: 'Scan of demo' }, { timeout: 4000 }),
    ).toBeInTheDocument();
    const table = await screen.findByRole('table');
    expect(within(table).getAllByRole('row')).toHaveLength(1 + FINDINGS.length);
  });

  it('renders scanned content as text, never as markup', async () => {
    db.scans.set(ID, completedScan());

    const { container } = renderRoute(`/scans/${ID}`);

    expect(
      await screen.findByText(new RegExp(XSS_PAYLOAD.replace(/[.*+?^${}()|[\]\\/]/g, '\\$&'))),
    ).toBeInTheDocument();
    expect(container.querySelector('script')).toBeNull();
    // Affected URLs are text, not links to the scanned site.
    const links = [...container.querySelectorAll('a')].map((a) => a.getAttribute('href') ?? '');
    expect(links.filter((href) => href.includes('127.0.0.1'))).toEqual([]);
  });

  it('shows a not-found state for an unknown scan', async () => {
    renderRoute('/scans/missing');

    expect(await screen.findByText('This scan is not available')).toBeInTheDocument();
  });
});
