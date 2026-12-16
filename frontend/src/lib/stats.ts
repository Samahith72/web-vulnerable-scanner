import { isFinished, type ScanSummary } from '../api/types';

export interface DashboardStats {
  /** All retained scans. */
  scansRun: number;
  /** Findings of the latest finished scan, or null if none has finished. */
  latestFindings: number | null;
  /** High-severity findings of the latest finished scan, or null if none has finished. */
  latestHigh: number | null;
  /** Average over all finished scans. */
  avgDurationMillis: number | null;
  latestFinished: ScanSummary | null;
  /** Finished scans, oldest first. */
  finishedChronological: ScanSummary[];
}

export function dashboardStats(scans: ScanSummary[]): DashboardStats {
  const finished = scans.filter((s) => isFinished(s.status));
  const durations = finished.map((s) => s.durationMillis).filter((d): d is number => d !== null);
  const latest = finished[0] ?? null;
  return {
    scansRun: scans.length,
    latestFindings: latest ? latest.totalFindings : null,
    latestHigh: latest ? latest.severityCounts.high : null,
    avgDurationMillis: durations.length ? durations.reduce((a, b) => a + b, 0) / durations.length : null,
    latestFinished: latest,
    finishedChronological: [...finished].reverse(),
  };
}
