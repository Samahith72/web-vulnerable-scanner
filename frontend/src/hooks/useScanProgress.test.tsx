import { QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import type { ReactNode } from 'react';
import { describe, expect, it } from 'vitest';
import type { Scan } from '../api/types';
import { completedScan, FINDINGS, runningScan } from '../test/fixtures';
import { testQueryClient } from '../test/render';
import { db, server } from '../test/server';
import { useScanProgress } from './useScanProgress';

const ID = completedScan().id;

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={testQueryClient()}>{children}</QueryClientProvider>;
}

describe('useScanProgress', () => {
  it('polls while the scan runs, shows live findings, and stops once it finishes', async () => {
    // The test moves the scan along; the hook only learns about it by polling.
    let current: Scan = runningScan();
    let calls = 0;
    server.use(
      http.get('/api/scans/:id', () => {
        calls++;
        return HttpResponse.json(current);
      }),
    );
    db.scans.set(ID, current);
    db.liveFindings.set(ID, [FINDINGS[1]!]);

    const { result } = renderHook(() => useScanProgress(ID), { wrapper });

    await waitFor(() => {
      expect(result.current.findings.map((f) => f.check)).toEqual(['Reflected XSS']);
    });
    expect(result.current.live).toBe(true);
    const callsWhileRunning = calls;
    await waitFor(
      () => {
        expect(calls).toBeGreaterThan(callsWhileRunning);
      },
      { timeout: 3000 },
    );

    current = completedScan();
    await waitFor(
      () => {
        expect(result.current.scan?.status).toBe('COMPLETED');
      },
      { timeout: 3000 },
    );
    expect(result.current.live).toBe(false);
    expect(result.current.findings).toHaveLength(FINDINGS.length);

    const callsWhenFinished = calls;
    await new Promise((resolve) => setTimeout(resolve, 1500));
    expect(calls).toBe(callsWhenFinished);
  }, 10_000);

  it('reports an unknown scan without retrying', async () => {
    let calls = 0;
    server.use(
      http.get('/api/scans/:id', () => {
        calls++;
        return HttpResponse.json({ error: 'Scan not found' }, { status: 404 });
      }),
    );

    const { result } = renderHook(() => useScanProgress('missing'), { wrapper });

    await waitFor(() => {
      expect(result.current.error).not.toBeNull();
    });
    expect(result.current.scan).toBeUndefined();
    expect(calls).toBe(1);
  });
});
