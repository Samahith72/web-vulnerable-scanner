import { Activity, AlertTriangle, Bug, Play, Timer } from 'lucide-react';
import { useMemo } from 'react';
import { useScans, useTargets } from '../api/queries';
import { Button, ButtonLink } from '../components/Button';
import { Card } from '../components/Card';
import { FindingsTrend } from '../components/charts/FindingsTrend';
import { OwaspBarChart } from '../components/charts/OwaspBarChart';
import { SeverityDonut } from '../components/charts/SeverityDonut';
import { KpiCard } from '../components/KpiCard';
import { PageHeader } from '../components/PageHeader';
import { ScanTable } from '../components/ScanTable';
import { EmptyState, ErrorState, LoadingState } from '../components/States';
import { useStartScan } from '../hooks/useStartScan';
import { formatDuration, shortId } from '../lib/format';
import { dashboardStats } from '../lib/stats';

/** Retained scans fit in one page (the server keeps at most 50). */
const ALL_RETAINED = { size: 100 } as const;

export function DashboardPage() {
  const scans = useScans(ALL_RETAINED);
  const targets = useTargets();
  const startScan = useStartScan();
  const demo = targets.data?.find((t) => t.demo);

  const stats = useMemo(() => dashboardStats(scans.data?.items ?? []), [scans.data]);

  const runDemo = demo ? (
    <Button
      size="lg"
      onClick={() => {
        startScan.mutate({ targetName: demo.name });
      }}
      disabled={startScan.isPending}
    >
      <Play className="size-5" aria-hidden="true" />
      {startScan.isPending ? 'Starting…' : 'Run demo scan'}
    </Button>
  ) : null;

  return (
    <>
      <PageHeader
        title="Dashboard"
        subtitle="Scans since the scanner last restarted. History is kept in memory only."
        // The empty state carries its own button; avoid showing two.
        actions={scans.isSuccess && stats.scansRun === 0 ? undefined : runDemo}
      />

      {scans.isLoading ? (
        <LoadingState label="Loading scans…" />
      ) : scans.isError ? (
        <ErrorState error={scans.error} title="Could not load scans" onRetry={() => void scans.refetch()} />
      ) : stats.scansRun === 0 ? (
        <EmptyState
          icon={<Activity className="size-8 text-emerald-500" aria-hidden="true" />}
          title="No scans yet"
          message="Run a scan of the built-in, deliberately vulnerable demo site to see findings, charts and reports."
          action={runDemo ?? <ButtonLink to="/scans/new">New scan</ButtonLink>}
        />
      ) : (
        <div className="space-y-6">
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <KpiCard
              label="Scans run"
              value={String(stats.scansRun)}
              hint="since last restart"
              Icon={Activity}
            />
            <KpiCard
              label="Findings"
              value={stats.latestFindings === null ? '—' : String(stats.latestFindings)}
              hint={stats.latestFinished ? 'latest scan' : 'no finished scan yet'}
              Icon={Bug}
            />
            <KpiCard
              label="High severity"
              value={stats.latestHigh === null ? '—' : String(stats.latestHigh)}
              hint={stats.latestFinished ? 'latest scan' : 'no finished scan yet'}
              Icon={AlertTriangle}
              tone="danger"
            />
            <KpiCard
              label="Avg scan duration"
              value={formatDuration(stats.avgDurationMillis)}
              hint="all finished scans"
              Icon={Timer}
            />
          </div>

          <div className="grid gap-6 lg:grid-cols-2">
            <Card
              title="Latest scan by severity"
              description={
                stats.latestFinished
                  ? `${stats.latestFinished.targetName} · scan ${shortId(stats.latestFinished.id)}`
                  : 'No finished scan yet'
              }
            >
              {stats.latestFinished ? (
                <SeverityDonut counts={stats.latestFinished.severityCounts} />
              ) : (
                <p className="text-sm text-slate-500 dark:text-slate-400">
                  Waiting for the first scan to finish.
                </p>
              )}
            </Card>
            <Card title="Latest scan by OWASP category" description="OWASP Top 10 (2021)">
              {stats.latestFinished && stats.latestFinished.owaspCounts.length > 0 ? (
                <OwaspBarChart counts={stats.latestFinished.owaspCounts} />
              ) : (
                <p className="text-sm text-slate-500 dark:text-slate-400">No categorised findings yet.</p>
              )}
            </Card>
          </div>

          <Card title="Findings per scan" description="Finished scans since last restart, oldest to newest">
            {stats.finishedChronological.length > 0 ? (
              <FindingsTrend scans={stats.finishedChronological} />
            ) : (
              <p className="text-sm text-slate-500 dark:text-slate-400">
                Waiting for the first scan to finish.
              </p>
            )}
          </Card>

          <Card
            title="Recent scans"
            actions={
              <ButtonLink to="/history" variant="ghost" size="sm">
                View all
              </ButtonLink>
            }
          >
            <ScanTable scans={(scans.data?.items ?? []).slice(0, 5)} caption="Five most recent scans" />
          </Card>
        </div>
      )}
    </>
  );
}
