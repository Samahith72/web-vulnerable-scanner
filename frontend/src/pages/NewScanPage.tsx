import { FlaskConical, Globe, Play } from 'lucide-react';
import { useState, type SubmitEvent } from 'react';
import { useMeta, useTargets } from '../api/queries';
import type { ScanProfile } from '../api/types';
import { Button } from '../components/Button';
import { Card } from '../components/Card';
import { PageHeader } from '../components/PageHeader';
import { EmptyState, ErrorState, LoadingState } from '../components/States';
import { Tooltip } from '../components/Tooltip';
import { useStartScan } from '../hooks/useStartScan';

const PROFILES: { value: ScanProfile; label: string; description: string }[] = [
  {
    value: 'QUICK',
    label: 'Quick',
    description: 'Headers, crawl (up to 30 pages), reflected XSS, CSRF tokens and JavaScript libraries.',
  },
  {
    value: 'FULL',
    label: 'Full',
    description: 'Deeper checks with request/response evidence.',
  },
];

const CARD =
  'flex cursor-pointer gap-3 rounded-xl border p-4 transition-colors has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-emerald-500';
const CARD_ON = 'border-emerald-500 bg-emerald-500/5';
const CARD_OFF = 'border-slate-200 hover:border-slate-300 dark:border-slate-800 dark:hover:border-slate-700';

export function NewScanPage() {
  const targets = useTargets();
  const meta = useMeta();
  const startScan = useStartScan();
  const [selected, setSelected] = useState<string | null>(null);
  const [profile, setProfile] = useState<ScanProfile>('QUICK');

  const list = targets.data ?? [];
  const target = selected ?? list.find((t) => t.demo)?.name ?? list[0]?.name ?? null;
  const fullAvailable = meta.data?.profiles.find((p) => p.name === 'FULL')?.available ?? false;

  function onSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (target) startScan.mutate({ targetName: target, profile });
  }

  return (
    <>
      <PageHeader
        title="New scan"
        subtitle="Only targets configured on the server can be scanned. You pick one; you cannot enter a URL."
      />
      {targets.isLoading ? (
        <LoadingState label="Loading targets…" />
      ) : targets.isError ? (
        <ErrorState
          error={targets.error}
          title="Could not load targets"
          onRetry={() => void targets.refetch()}
        />
      ) : list.length === 0 ? (
        <EmptyState
          title="No targets configured"
          message="Add targets under scanner.targets in the server configuration."
        />
      ) : (
        <form onSubmit={onSubmit} className="space-y-6">
          <Card title="Target">
            <fieldset>
              <legend className="sr-only">Target</legend>
              <div className="grid gap-3 md:grid-cols-2">
                {list.map((t) => {
                  const on = t.name === target;
                  const Icon = t.demo ? FlaskConical : Globe;
                  return (
                    <label key={t.name} className={`${CARD} ${on ? CARD_ON : CARD_OFF}`}>
                      <input
                        type="radio"
                        name="target"
                        value={t.name}
                        checked={on}
                        onChange={() => {
                          setSelected(t.name);
                        }}
                        className="sr-only"
                      />
                      <Icon
                        className={`mt-0.5 size-5 shrink-0 ${on ? 'text-emerald-500' : 'text-slate-400'}`}
                        aria-hidden="true"
                      />
                      <span>
                        <span className="flex items-center gap-2 font-medium">
                          {t.name}
                          {t.demo && (
                            <span className="rounded bg-emerald-500/15 px-1.5 py-0.5 text-xs text-emerald-700 dark:text-emerald-300">
                              demo
                            </span>
                          )}
                        </span>
                        <span className="mt-1 block text-sm text-slate-500 dark:text-slate-400">
                          {t.description || 'No description'}
                        </span>
                      </span>
                    </label>
                  );
                })}
              </div>
            </fieldset>
          </Card>

          <Card title="Profile">
            <fieldset>
              <legend className="sr-only">Profile</legend>
              <div className="grid gap-3 md:grid-cols-2">
                {PROFILES.map((p) => {
                  const available = p.value === 'QUICK' || fullAvailable;
                  const on = p.value === profile;
                  const card = (
                    <label
                      className={`${CARD} w-full ${on ? CARD_ON : CARD_OFF} ${available ? '' : 'cursor-not-allowed opacity-60'}`}
                    >
                      <input
                        type="radio"
                        name="profile"
                        value={p.value}
                        checked={on}
                        disabled={!available}
                        onChange={() => {
                          setProfile(p.value);
                        }}
                        className="sr-only"
                      />
                      <span>
                        <span className="flex items-center gap-2 font-medium">
                          {p.label}
                          {!available && (
                            <span className="rounded bg-slate-500/15 px-1.5 py-0.5 text-xs text-slate-600 dark:text-slate-300">
                              coming soon
                            </span>
                          )}
                        </span>
                        <span className="mt-1 block text-sm text-slate-500 dark:text-slate-400">
                          {p.description}
                        </span>
                      </span>
                    </label>
                  );
                  return available ? (
                    <div key={p.value}>{card}</div>
                  ) : (
                    <Tooltip key={p.value} text="Coming soon with the scan engine upgrade">
                      {card}
                    </Tooltip>
                  );
                })}
              </div>
            </fieldset>
          </Card>

          <div className="flex flex-wrap items-center gap-4">
            <Button type="submit" size="lg" disabled={!target || startScan.isPending}>
              <Play className="size-5" aria-hidden="true" />
              {startScan.isPending ? 'Starting…' : 'Start scan'}
            </Button>
            {meta.data && (
              <p className="text-sm text-slate-500 dark:text-slate-400">
                Up to {meta.data.rateLimit.maxScans} scans per{' '}
                {Math.round(meta.data.rateLimit.windowSeconds / 60)} minutes per client.
              </p>
            )}
          </div>
        </form>
      )}
    </>
  );
}
