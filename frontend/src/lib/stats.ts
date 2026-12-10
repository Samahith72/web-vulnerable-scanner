import { isFinished, type ScanSummary } from '../api/types';

export interface DashboardStats {
  scansRun: number;
  totalFindings: number;
  highFindings: number;
  avgDurationMillis: number | null;
  latestFinished: ScanSummary | null;
  /** Finished scans, oldest first. */
  finishedChronological: ScanSummary[];
}

export function dashboardStats(scans: ScanSummary[]): DashboardStats {
  const finished = scans.filter((s) => isFinished(s.status));
  const durations = finished.map((s) => s.durationMillis).filter((d): d is number => d !== null);
  return {
    scansRun: scans.length,
    totalFindings: scans.reduce((sum, s) => sum + s.totalFindings, 0),
    highFindings: scans.reduce((sum, s) => sum + s.severityCounts.high, 0),
    avgDurationMillis: durations.length ? durations.reduce((a, b) => a + b, 0) / durations.length : null,
    latestFinished: finished[0] ?? null,
    finishedChronological: [...finished].reverse(),
  };
}
