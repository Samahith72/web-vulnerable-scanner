import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { server } from '../test/server';
import { ApiError, api } from './client';

describe('api client', () => {
  it('reads the retry hint from a 429 body', async () => {
    server.use(
      http.post('/api/scans', () =>
        HttpResponse.json(
          { error: 'Too many scans', retryAfterSeconds: 120 },
          { status: 429, headers: { 'Retry-After': '120' } },
        ),
      ),
    );

    const error = await api.startScan('demo').catch((e: unknown) => e);

    expect(error).toBeInstanceOf(ApiError);
    const apiError = error as ApiError;
    expect(apiError.isRateLimited).toBe(true);
    expect(apiError.retryAfterSeconds).toBe(120);
    expect(apiError.message).toBe('Too many scans');
  });

  it('falls back to the Retry-After header for a busy scanner', async () => {
    server.use(
      http.post('/api/scans', () =>
        HttpResponse.json({ error: 'Busy' }, { status: 503, headers: { 'Retry-After': '30' } }),
      ),
    );

    const error = (await api.startScan('demo').catch((e: unknown) => e)) as ApiError;

    expect(error.isBusy).toBe(true);
    expect(error.retryAfterSeconds).toBe(30);
  });

  it('sends findings filters as query parameters', async () => {
    let seen = '';
    server.use(
      http.get('/api/scans/:id/findings', ({ request }) => {
        seen = new URL(request.url).search;
        return HttpResponse.json([]);
      }),
    );

    await api.findings('abc', { severity: ['High', 'Medium'], owasp: 'A03', q: 'x s' });

    expect(new URLSearchParams(seen).get('severity')).toBe('High,Medium');
    expect(new URLSearchParams(seen).get('owasp')).toBe('A03');
    expect(new URLSearchParams(seen).get('q')).toBe('x s');
  });

  it('reports network failures as status 0', async () => {
    server.use(http.get('/api/meta', () => HttpResponse.error()));

    const error = (await api.meta().catch((e: unknown) => e)) as ApiError;

    expect(error.status).toBe(0);
  });
});
