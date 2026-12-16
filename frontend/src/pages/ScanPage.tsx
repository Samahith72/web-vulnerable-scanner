import { AlertOctagon, Clock, FileCode2, FileDown, FileText, Search, X } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { exportUrls } from '../api/client';
import { useFindings } from '../api/queries';
import type { Finding, FindingFilters, Scan, Severity } from '../api/types';
import { SeverityBadge, StatusBadge } from '../components/Badges';
import { buttonClass } from '../components/Button';
import { Card } from '../components/Card';
import { FindingsTable } from '../components/FindingsTable';
import { PageHeader } from '../components/PageHeader';
import { PhaseStepper } from '../components/PhaseStepper';
import { EmptyState, ErrorState, LoadingState } from '../components/States';
import { useElapsed } from '../hooks/useElapsed';
import { useScanProgress } from '../hooks/useScanProgress';
import { formatCompactDateTime, formatDateTime, formatDuration, shortId } from '../lib/format';
import { owaspShortId } from '../lib/owasp';
import { PHASE_DESCRIPTIONS } from '../lib/phases';
import { SEVERITIES, SEVERITY_CLASSES, countFor, isSeverity } from '../lib/severity';

export function ScanPage() {
  const { scanId = '' } = useParams();
  const { scan, findings, live, isLoading, error } = useScanProgress(scanId);

  if (isLoading) return <LoadingState label="Loading scan…" />;
  if (error || !scan) {
    return (
      <>
        <PageHeader title="Scan not found" breadcrumb={<Link to="/history">History</Link>} />
        <ErrorState
          error={error ?? new Error('Scan not found.')}
          title="This scan is not available"
          onRetry={() => {
            window.location.reload();
          }}
        />
        <p className="mt-4 text-center text-sm text-slate-500 dark:text-slate-400">
          Scans are kept in memory, so they disappear when the scanner restarts.
        </p>
      </>
    );
  }

  return live ? <ProgressView scan={scan} findings={findings} /> : <ResultView scan={scan} />;
}

function Breadcrumb({ scan }: { scan: Scan }) {
  return (
    <>
      <Link to="/history" className="hover:underline">
        History
      </Link>
      <span aria-hidden="true"> / </span>
      <span>Scan {shortId(scan.id)}</span>
    </>
  );
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <dt className="text-xs font-medium tracking-wide text-slate-500 uppercase dark:text-slate-400">
        {label}
      </dt>
      <dd className="mt-1 font-mono text-xl font-semibold tabular-nums">{value}</dd>
    </div>
  );
}

/** Live view while the scan is queued or running. */
function ProgressView({ scan, findings }: { scan: Scan; findings: Finding[] }) {
  const elapsed = useElapsed(scan.startedAt, scan.status === 'RUNNING', scan.durationMillis);
  const phase = scan.progress.phase;

  return (
    <>
      <PageHeader
        title={`Scanning ${scan.targetName}`}
        subtitle={<StatusBadge status={scan.status} />}
        breadcrumb={<Breadcrumb scan={scan} />}
      />
      <div className="space-y-6">
        <Card title="Progress">
          <PhaseStepper phases={scan.plannedPhases} current={phase} status={scan.status} />
          <p className="mt-4 text-sm text-slate-600 dark:text-slate-300" aria-live="polite">
            {scan.status === 'QUEUED'
              ? 'Waiting for a free scan slot…'
              : phase
                ? `${PHASE_DESCRIPTIONS[phase]}…`
                : 'Starting…'}
          </p>
          <dl className="mt-6 grid grid-cols-3 gap-4 border-t border-slate-200 pt-4 dark:border-slate-800">
            <Stat label="Pages crawled" value={String(scan.progress.pagesVisited)} />
            <Stat label="Findings" value={String(scan.progress.findingsSoFar)} />
            <Stat label="Elapsed" value={formatDuration(elapsed)} />
          </dl>
        </Card>

        <Card title="Findings so far" description="New findings appear as each phase completes.">
          {findings.length === 0 ? (
            <p className="text-sm text-slate-500 dark:text-slate-400">No findings yet.</p>
          ) : (
            <ul className="divide-y divide-slate-100 dark:divide-slate-800/70" aria-label="Findings so far">
              {findings.map((f) => (
                <li key={f.id} className="flex items-center gap-3 py-2 text-sm">
                  <SeverityBadge severity={f.severity} />
                  <span className="font-medium">{f.check}</span>
                  <span className="truncate font-mono text-xs text-slate-500 dark:text-slate-400">
                    {f.displayUrl ?? ''}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </>
  );
}

function useDebounced<T>(value: T, delayMs: number): T {
  const [debounced, setDebounced] = useState(value);
  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebounced(value);
    }, delayMs);
    return () => {
      window.clearTimeout(timer);
    };
  }, [value, delayMs]);
  return debounced;
}

/** Filters live in the URL so a filtered view can be shared or reloaded. */
function useFindingFilters() {
  const [params, setParams] = useSearchParams();
  const severity = (params.get('severity') ?? '').split(',').filter(isSeverity);
  const owasp = params.get('owasp') ?? '';
  const q = params.get('q') ?? '';

  function update(changes: Record<string, string>) {
    setParams(
      (prev) => {
        const next = new URLSearchParams(prev);
        for (const [key, value] of Object.entries(changes)) {
          if (value) next.set(key, value);
          else next.delete(key);
        }
        return next;
      },
      { replace: true },
    );
  }

  return {
    severity,
    owasp,
    q,
    toggleSeverity: (s: Severity) => {
      const set = new Set(severity);
      if (set.has(s)) set.delete(s);
      else set.add(s);
      update({ severity: SEVERITIES.filter((x) => set.has(x)).join(',') });
    },
    setOwasp: (value: string) => {
      update({ owasp: value });
    },
    setQ: (value: string) => {
      update({ q: value });
    },
    clear: () => {
      update({ severity: '', owasp: '', q: '' });
    },
  };
}

/** The finished scan: summary, filters, findings table and exports. */
function ResultView({ scan }: { scan: Scan }) {
  const filters = useFindingFilters();
  const [search, setSearch] = useState(filters.q);
  const debouncedSearch = useDebounced(search, 250);
  const { setQ } = filters;

  useEffect(() => {
    setQ(debouncedSearch.trim());
    // eslint-disable-next-line react-hooks/exhaustive-deps -- setQ changes identity every render
  }, [debouncedSearch]);

  const query: FindingFilters = {
    ...(filters.severity.length ? { severity: filters.severity } : {}),
    ...(filters.owasp ? { owasp: filters.owasp } : {}),
    ...(filters.q ? { q: filters.q } : {}),
  };
  const findings = useFindings(scan.id, query);
  const filtered = filters.severity.length > 0 || filters.owasp !== '' || filters.q !== '';

  return (
    <>
      <PageHeader
        title={`Scan of ${scan.targetName}`}
        subtitle={`Scan ${shortId(scan.id)} · ${scan.profile.toLowerCase()} profile`}
        breadcrumb={<Breadcrumb scan={scan} />}
        actions={
          <>
            <a
              href={exportUrls.htmlReport(scan.id)}
              target="_blank"
              rel="noopener"
              className={buttonClass('secondary')}
            >
              <FileText className="size-4" aria-hidden="true" />
              HTML report
            </a>
            <a
              href={exportUrls.json(scan.id)}
              download={`scan-${scan.id}.json`}
              className={buttonClass('secondary')}
            >
              <FileDown className="size-4" aria-hidden="true" />
              JSON
            </a>
          </>
        }
      />

      <div className="space-y-6">
        <Card>
          <dl className="grid grid-cols-2 gap-4 sm:grid-cols-3 lg:grid-cols-6">
            <div>
              <dt className="text-xs font-medium tracking-wide text-slate-500 uppercase dark:text-slate-400">
                Status
              </dt>
              <dd className="mt-1">
                <StatusBadge status={scan.status} />
              </dd>
            </div>
            <Stat label="Target" value={scan.targetName} />
            <Stat label="Duration" value={formatDuration(scan.durationMillis)} />
            <Stat label="Pages" value={String(scan.pagesCrawled.length)} />
            <Stat label="Forms" value={String(scan.formsFound)} />
            <div>
              <dt className="text-xs font-medium tracking-wide text-slate-500 uppercase dark:text-slate-400">
                Finished
              </dt>
              <dd className="mt-1 flex items-center gap-1 text-sm whitespace-nowrap">
                <Clock className="size-4 shrink-0 text-slate-400" aria-hidden="true" />
                {scan.finishedAt ? (
                  <time
                    dateTime={scan.finishedAt}
                    title={formatDateTime(scan.finishedAt)}
                    className="font-mono tabular-nums"
                  >
                    {formatCompactDateTime(scan.finishedAt)}
                  </time>
                ) : (
                  '—'
                )}
              </dd>
            </div>
          </dl>
          {scan.error && (
            <p
              role="alert"
              className="mt-4 flex items-center gap-2 rounded-lg bg-red-500/10 px-3 py-2 text-sm text-red-700 dark:text-red-300"
            >
              <AlertOctagon className="size-4 shrink-0" aria-hidden="true" />
              {scan.error}
            </p>
          )}
          {scan.status === 'TIMED_OUT' && (
            <p className="mt-4 rounded-lg bg-amber-500/10 px-3 py-2 text-sm text-amber-800 dark:text-amber-300">
              The scan hit its time limit, so these results are partial.
            </p>
          )}
        </Card>

        <Card title="Findings">
          <div className="mb-4 flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
            <div className="flex flex-wrap gap-2" role="group" aria-label="Filter by severity">
              {SEVERITIES.map((s) => {
                const on = filters.severity.includes(s);
                return (
                  <button
                    key={s}
                    type="button"
                    aria-pressed={on}
                    onClick={() => {
                      filters.toggleSeverity(s);
                    }}
                    className={`inline-flex items-center gap-2 rounded-full px-3 py-1 text-sm font-medium ring-1 ring-inset focus-visible:outline-2 focus-visible:outline-emerald-500 ${
                      on
                        ? SEVERITY_CLASSES[s]
                        : 'text-slate-600 ring-slate-300 hover:bg-slate-100 dark:text-slate-300 dark:ring-slate-700 dark:hover:bg-slate-800'
                    }`}
                  >
                    {s}
                    <span className="font-mono tabular-nums">{countFor(scan.severityCounts, s)}</span>
                  </button>
                );
              })}
            </div>
            <div className="flex min-w-0 flex-wrap gap-2">
              <label className="sr-only" htmlFor="owasp-filter">
                OWASP category
              </label>
              <select
                id="owasp-filter"
                value={filters.owasp}
                onChange={(e) => {
                  filters.setOwasp(e.target.value);
                }}
                className="w-full min-w-0 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm sm:w-auto sm:max-w-xs dark:border-slate-700 dark:bg-slate-900"
              >
                <option value="">All OWASP categories</option>
                {scan.owaspCounts.map((o) => (
                  <option key={o.id} value={o.id}>
                    {`${owaspShortId(o.id)} ${o.name} (${o.count})`}
                  </option>
                ))}
              </select>
              <div className="relative w-full sm:w-auto">
                <Search
                  className="pointer-events-none absolute top-2 left-2.5 size-4 text-slate-400"
                  aria-hidden="true"
                />
                <label className="sr-only" htmlFor="finding-search">
                  Search findings
                </label>
                <input
                  id="finding-search"
                  type="search"
                  value={search}
                  onChange={(e) => {
                    setSearch(e.target.value);
                  }}
                  placeholder="Search check, URL, description"
                  className="w-full rounded-lg border border-slate-300 bg-white py-1.5 pr-3 pl-8 text-sm sm:w-64 dark:border-slate-700 dark:bg-slate-900"
                />
              </div>
              {filtered && (
                <button
                  type="button"
                  onClick={() => {
                    setSearch('');
                    filters.clear();
                  }}
                  className={buttonClass('ghost', 'sm')}
                >
                  <X className="size-4" aria-hidden="true" />
                  Clear filters
                </button>
              )}
            </div>
          </div>

          {findings.isLoading ? (
            <LoadingState label="Loading findings…" />
          ) : findings.isError ? (
            <ErrorState
              error={findings.error}
              title="Could not load findings"
              onRetry={() => void findings.refetch()}
            />
          ) : (findings.data ?? []).length === 0 ? (
            <EmptyState
              icon={<FileCode2 className="size-8 text-slate-400" aria-hidden="true" />}
              title={filtered ? 'No findings match these filters' : 'No findings'}
              message={filtered ? 'Try clearing a filter.' : 'The scan found no issues.'}
            />
          ) : (
            <>
              <p className="mb-2 text-sm text-slate-500 dark:text-slate-400" aria-live="polite">
                {findings.data?.length} of {scan.findings?.length ?? scan.progress.findingsSoFar} findings
              </p>
              <FindingsTable scanId={scan.id} findings={findings.data ?? []} />
            </>
          )}
        </Card>
      </div>
    </>
  );
}
