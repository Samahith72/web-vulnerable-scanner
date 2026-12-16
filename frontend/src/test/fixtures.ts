import type { Finding, Scan, ScanSummary, SeverityCounts, Target } from '../api/types';

/** A payload as the scanner reports it: it must only ever appear as text. */
export const XSS_PAYLOAD = '<script>xss_feedfacecafebeef</script>';

export const TARGETS: Target[] = [
  { name: 'demo', description: 'Built-in deliberately vulnerable shop', demo: true },
  { name: 'dvwa', description: 'Damn Vulnerable Web Application lab', demo: false },
];

const owasp = (id: string, name: string) => ({
  id,
  name,
  url: `https://owasp.org/Top10/${id}_2021-${name.replaceAll(' ', '_')}/`,
});

export const FINDINGS: Finding[] = [
  {
    id: 0,
    check: 'Missing Security Header',
    severity: 'Low',
    owasp: owasp('A05', 'Security Misconfiguration'),
    cwe: null,
    url: 'http://127.0.0.1:8080/demo/',
    displayUrl: '/demo/',
    description: 'X-Frame-Options is missing.',
    recommendation: 'Send X-Frame-Options: DENY.',
    evidence: null,
  },
  {
    id: 1,
    check: 'Reflected XSS',
    severity: 'High',
    owasp: owasp('A03', 'Injection'),
    cwe: null,
    url: `http://127.0.0.1:8080/demo/search?q=${XSS_PAYLOAD}`,
    displayUrl: `/demo/search?q=${XSS_PAYLOAD}`,
    description: `The payload ${XSS_PAYLOAD} was reflected without encoding.`,
    recommendation: 'Encode output for its HTML context.',
    evidence: null,
  },
  {
    id: 2,
    check: 'Missing CSRF Token',
    severity: 'Medium',
    owasp: owasp('A01', 'Broken Access Control'),
    cwe: null,
    url: 'http://127.0.0.1:8080/demo/account',
    displayUrl: '/demo/account',
    description: 'A POST form has no CSRF token.',
    recommendation: 'Add a per-session CSRF token.',
    evidence: null,
  },
];

export function countsOf(findings: Finding[]): SeverityCounts {
  const n = (s: Finding['severity']) => findings.filter((f) => f.severity === s).length;
  return { high: n('High'), medium: n('Medium'), low: n('Low'), error: n('Error') };
}

export function owaspCountsOf(findings: Finding[]) {
  const map = new Map<string, { id: string; name: string; count: number }>();
  for (const f of findings) {
    if (!f.owasp) continue;
    const entry = map.get(f.owasp.id) ?? { id: f.owasp.id, name: f.owasp.name, count: 0 };
    entry.count++;
    map.set(f.owasp.id, entry);
  }
  return [...map.values()];
}

export function completedScan(overrides: Partial<Scan> = {}): Scan {
  const findings = overrides.findings ?? FINDINGS;
  return {
    id: '3f2a9c1e-0000-4000-8000-000000000001',
    targetName: 'demo',
    profile: 'QUICK',
    plannedPhases: ['HEADERS', 'CRAWL', 'XSS', 'CSRF', 'JS'],
    status: 'COMPLETED',
    progress: { phase: 'JS', pagesVisited: 7, findingsSoFar: findings.length },
    queuedAt: '2026-12-10T10:00:00Z',
    startedAt: '2026-12-10T10:00:00.100Z',
    finishedAt: '2026-12-10T10:00:04.100Z',
    durationMillis: 4000,
    formsFound: 3,
    pagesCrawled: Array.from({ length: 7 }, (_, i) => `http://127.0.0.1:8080/demo/p${i}`),
    severityCounts: countsOf(findings),
    owaspCounts: owaspCountsOf(findings),
    error: null,
    ...overrides,
    findings,
  };
}

/** A running scan: no findings list yet (the UI fetches live findings separately). */
export function runningScan(overrides: Partial<Scan> = {}): Scan {
  return {
    ...completedScan({
      status: 'RUNNING',
      progress: { phase: 'CRAWL', pagesVisited: 3, findingsSoFar: 1 },
      finishedAt: null,
      durationMillis: 1200,
      ...overrides,
    }),
    findings: null,
  };
}

export function summaryOf(scan: Scan): ScanSummary {
  return {
    id: scan.id,
    targetName: scan.targetName,
    profile: scan.profile,
    status: scan.status,
    phase: scan.progress.phase,
    queuedAt: scan.queuedAt,
    startedAt: scan.startedAt,
    finishedAt: scan.finishedAt,
    durationMillis: scan.durationMillis,
    pagesVisited: scan.progress.pagesVisited,
    totalFindings: scan.progress.findingsSoFar,
    severityCounts: scan.severityCounts,
    owaspCounts: scan.owaspCounts,
  };
}
