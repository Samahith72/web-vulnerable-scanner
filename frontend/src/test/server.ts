import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import type { Finding, Meta, Scan } from '../api/types';
import { FINDINGS, TARGETS, summaryOf } from './fixtures';

/** In-memory stand-in for the backend. Tests put scans in `db` or override handlers. */
export const db = {
  scans: new Map<string, Scan>(),
  /** Findings returned for a scan that is still running. */
  liveFindings: new Map<string, Finding[]>(),
  reset() {
    this.scans.clear();
    this.liveFindings.clear();
  },
};

export const META: Meta = {
  version: '2.0.0-test',
  startedAt: '2026-12-10T09:00:00Z',
  uptimeSeconds: 3725,
  retainedScans: 0,
  maxRetainedScans: 50,
  maxPagesPerScan: 30,
  rateLimit: { maxScans: 5, windowSeconds: 600 },
  profiles: [
    { name: 'QUICK', available: true },
    { name: 'FULL', available: false },
  ],
};

const notFound = (what: string) => HttpResponse.json({ error: `${what} not found` }, { status: 404 });

export const handlers = [
  http.get('/api/targets', () => HttpResponse.json(TARGETS)),
  http.get('/api/meta', () => HttpResponse.json({ ...META, retainedScans: db.scans.size })),
  http.get('/api/scans', ({ request }) => {
    const params = new URL(request.url).searchParams;
    const items = [...db.scans.values()]
      .filter((s) => !params.get('target') || s.targetName === params.get('target'))
      .filter((s) => !params.get('status') || s.status === params.get('status'))
      .map(summaryOf);
    const size = Number(params.get('size') ?? 20);
    return HttpResponse.json({ items, page: 0, size, totalItems: items.length, totalPages: 1 });
  }),
  http.get('/api/scans/:id', ({ params }) => {
    const scan = db.scans.get(String(params.id));
    return scan ? HttpResponse.json(scan) : notFound('Scan');
  }),
  http.get('/api/scans/:id/findings', ({ params, request }) => {
    const scan = db.scans.get(String(params.id));
    if (!scan) return notFound('Scan');
    const search = new URL(request.url).searchParams;
    const severities = search.get('severity')?.split(',') ?? [];
    const owasp = search.get('owasp');
    const q = search.get('q')?.toLowerCase();
    const all = scan.findings ?? db.liveFindings.get(scan.id) ?? [];
    return HttpResponse.json(
      all
        .filter((f) => severities.length === 0 || severities.includes(f.severity))
        .filter((f) => !owasp || f.owasp?.id === owasp)
        .filter((f) => !q || `${f.check} ${f.url ?? ''} ${f.description}`.toLowerCase().includes(q)),
    );
  }),
  http.get('/api/scans/:id/findings/:findingId', ({ params }) => {
    const scan = db.scans.get(String(params.id));
    const finding = scan?.findings?.find((f) => f.id === Number(params.findingId));
    return finding ? HttpResponse.json(finding) : notFound('Finding');
  }),
  http.post('/api/scans', () =>
    HttpResponse.json({ id: '3f2a9c1e-0000-4000-8000-00000000abcd', status: 'QUEUED' }, { status: 202 }),
  ),
];

export const server = setupServer(...handlers);

export { FINDINGS };
