import { GitCompareArrows } from 'lucide-react';
import { useSearchParams } from 'react-router';
import { useScans, useTargets } from '../api/queries';
import type { ScanStatus } from '../api/types';
import { Button, ButtonLink } from '../components/Button';
import { Card } from '../components/Card';
import { PageHeader } from '../components/PageHeader';
import { ScanTable } from '../components/ScanTable';
import { EmptyState, ErrorState, LoadingState } from '../components/States';
import { Tooltip } from '../components/Tooltip';

const STATUSES: { value: ScanStatus; label: string }[] = [
  { value: 'QUEUED', label: 'Queued' },
  { value: 'RUNNING', label: 'Running' },
  { value: 'COMPLETED', label: 'Completed' },
  { value: 'FAILED', label: 'Failed' },
  { value: 'TIMED_OUT', label: 'Timed out' },
];

function isStatus(value: string): value is ScanStatus {
  return STATUSES.some((s) => s.value === value);
}

const SELECT =
  'rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm dark:border-slate-700 dark:bg-slate-900';

export function HistoryPage() {
  const [params, setParams] = useSearchParams();
  const target = params.get('target') ?? '';
  const statusParam = params.get('status') ?? '';
  const status = isStatus(statusParam) ? statusParam : undefined;

  const targets = useTargets();
  const scans = useScans({ size: 100, ...(target ? { target } : {}), ...(status ? { status } : {}) });

  function setFilter(key: string, value: string) {
    setParams(
      (prev) => {
        const next = new URLSearchParams(prev);
        if (value) next.set(key, value);
        else next.delete(key);
        return next;
      },
      { replace: true },
    );
  }

  const items = scans.data?.items ?? [];
  const filtered = target !== '' || status !== undefined;

  return (
    <>
      <PageHeader
        title="History"
        subtitle="Every scan kept in memory since the scanner last restarted, newest first."
        actions={
          <Tooltip text="Comparing two scans is coming soon" align="end">
            <Button variant="secondary" disabled>
              <GitCompareArrows className="size-4" aria-hidden="true" />
              Compare
            </Button>
          </Tooltip>
        }
      />
      <Card>
        <div className="mb-4 flex flex-wrap items-end gap-3">
          <div>
            <label
              htmlFor="history-target"
              className="mb-1 block text-xs font-medium text-slate-500 dark:text-slate-400"
            >
              Target
            </label>
            <select
              id="history-target"
              className={SELECT}
              value={target}
              onChange={(e) => {
                setFilter('target', e.target.value);
              }}
            >
              <option value="">All targets</option>
              {(targets.data ?? []).map((t) => (
                <option key={t.name} value={t.name}>
                  {t.name}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label
              htmlFor="history-status"
              className="mb-1 block text-xs font-medium text-slate-500 dark:text-slate-400"
            >
              Status
            </label>
            <select
              id="history-status"
              className={SELECT}
              value={status ?? ''}
              onChange={(e) => {
                setFilter('status', e.target.value);
              }}
            >
              <option value="">All statuses</option>
              {STATUSES.map((s) => (
                <option key={s.value} value={s.value}>
                  {s.label}
                </option>
              ))}
            </select>
          </div>
          {scans.data && (
            <p className="ml-auto text-sm text-slate-500 dark:text-slate-400" aria-live="polite">
              {scans.data.totalItems} {scans.data.totalItems === 1 ? 'scan' : 'scans'}
            </p>
          )}
        </div>

        {scans.isLoading ? (
          <LoadingState label="Loading scans…" />
        ) : scans.isError ? (
          <ErrorState error={scans.error} title="Could not load scans" onRetry={() => void scans.refetch()} />
        ) : items.length === 0 ? (
          <EmptyState
            title={filtered ? 'No scans match these filters' : 'No scans yet'}
            message={
              filtered
                ? 'Try another target or status.'
                : 'Scans you run appear here until the scanner restarts.'
            }
            action={filtered ? undefined : <ButtonLink to="/scans/new">New scan</ButtonLink>}
          />
        ) : (
          <ScanTable scans={items} caption="Retained scans, newest first" />
        )}
      </Card>
    </>
  );
}
