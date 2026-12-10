import { screen, waitFor, within } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { completedScan } from '../test/fixtures';
import { renderRoute } from '../test/render';
import { db, server } from '../test/server';

describe('Dashboard', () => {
  it('shows an empty state with a demo scan button when nothing has run', async () => {
    renderRoute('/');

    expect(await screen.findByText('No scans yet')).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Run demo scan' })).toBeEnabled();
  });

  it('shows KPIs, charts and recent scans', async () => {
    db.scans.set('a', completedScan({ id: 'a' }));
    db.scans.set('b', completedScan({ id: 'b', durationMillis: 2000 }));

    renderRoute('/');

    const scansRun = await screen.findByText('Scans run');
    expect(within(scansRun.closest('div')!.parentElement!).getByText('2')).toBeInTheDocument();
    expect(screen.getByText('Latest scan by severity')).toBeInTheDocument();
    expect(screen.getByText('Findings per scan')).toBeInTheDocument();
    expect(screen.getAllByText(/since last restart/i).length).toBeGreaterThan(0);
    expect(screen.getByText('Recent scans')).toBeInTheDocument();
  });

  it('starts the demo scan and opens its progress page', async () => {
    const { user, router } = renderRoute('/');

    await user.click(await screen.findByRole('button', { name: 'Run demo scan' }));

    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/scans/3f2a9c1e-0000-4000-8000-00000000abcd');
    });
  });

  it('shows the retry time when rate limited', async () => {
    server.use(
      http.post('/api/scans', () =>
        HttpResponse.json({ error: 'Too many scans', retryAfterSeconds: 125 }, { status: 429 }),
      ),
    );
    const { user, router } = renderRoute('/');

    await user.click(await screen.findByRole('button', { name: 'Run demo scan' }));

    expect(await screen.findByText('Rate limit reached')).toBeInTheDocument();
    expect(screen.getByText(/2m 05s/)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
  });

  it('says so when the scanner is busy', async () => {
    server.use(
      http.post('/api/scans', () =>
        HttpResponse.json({ error: 'Busy' }, { status: 503, headers: { 'Retry-After': '30' } }),
      ),
    );
    const { user } = renderRoute('/');

    await user.click(await screen.findByRole('button', { name: 'Run demo scan' }));

    expect(await screen.findByText('Scanner busy')).toBeInTheDocument();
    expect(screen.getByText(/30s/)).toBeInTheDocument();
  });

  it('shows an error state when scans cannot be loaded', async () => {
    server.use(http.get('/api/scans', () => HttpResponse.json({ error: 'boom' }, { status: 500 })));

    renderRoute('/');

    expect(await screen.findByText('Could not load scans')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /try again|retry/i })).toBeInTheDocument();
  });
});
