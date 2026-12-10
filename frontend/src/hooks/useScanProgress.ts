import { useQuery } from '@tanstack/react-query';
import { ApiError, api } from '../api/client';
import { queryKeys } from '../api/queries';
import { isFinished, type Finding, type Scan } from '../api/types';

/** How often a running scan is polled. */
export const POLL_INTERVAL_MS = 1000;

export interface ScanProgress {
  /** The scan, or undefined while the first response is loading. */
  scan: Scan | undefined;
  /** Findings so far while running; all findings once finished. */
  findings: Finding[];
  /** True while updates keep arriving (QUEUED or RUNNING). */
  live: boolean;
  isLoading: boolean;
  error: Error | null;
}

/**
 * Live state of one scan.
 *
 * This is the only place that knows how updates arrive. Today it polls
 * GET /api/scans/{id} (and its findings) every second while the scan runs and stops when it
 * finishes. When the backend gains server-sent events, swap the internals for an EventSource
 * that writes into the same query cache; components keep using this hook unchanged.
 */
export function useScanProgress(scanId: string): ScanProgress {
  const scanQuery = useQuery({
    queryKey: queryKeys.scan(scanId),
    queryFn: ({ signal }) => api.scan(scanId, signal),
    refetchInterval: (q) => (q.state.data && isFinished(q.state.data.status) ? false : POLL_INTERVAL_MS),
    refetchIntervalInBackground: false,
    retry: (count, error) => !(error instanceof ApiError && error.isNotFound) && count < 2,
  });

  const scan = scanQuery.data;
  const live = scan !== undefined && !isFinished(scan.status);

  // While running, the scan response carries no findings list: fetch the live findings alongside.
  const liveFindings = useQuery({
    queryKey: queryKeys.liveFindings(scanId),
    queryFn: ({ signal }) => api.findings(scanId, {}, signal),
    enabled: live,
    refetchInterval: live ? POLL_INTERVAL_MS : false,
  });

  const findings = scan?.findings ?? liveFindings.data ?? [];

  return {
    scan,
    findings,
    live,
    isLoading: scanQuery.isLoading,
    error: scanQuery.error,
  };
}
