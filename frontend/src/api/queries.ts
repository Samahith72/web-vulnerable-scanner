import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { api } from './client';
import type { FindingFilters, ScanListParams } from './types';

export const queryKeys = {
  targets: ['targets'] as const,
  meta: ['meta'] as const,
  scans: (params: ScanListParams) => ['scans', params] as const,
  allScans: ['scans'] as const,
  scan: (id: string) => ['scan', id] as const,
  findings: (id: string, filters: FindingFilters) => ['scan', id, 'findings', filters] as const,
  /** Kept apart from `findings`: a list cached mid-scan must never stand in for the final one. */
  liveFindings: (id: string) => ['scan', id, 'liveFindings'] as const,
  finding: (id: string, findingId: number) => ['scan', id, 'finding', findingId] as const,
};

export function useTargets() {
  return useQuery({
    queryKey: queryKeys.targets,
    queryFn: ({ signal }) => api.targets(signal),
    staleTime: 5 * 60_000,
  });
}

export function useMeta() {
  return useQuery({ queryKey: queryKeys.meta, queryFn: ({ signal }) => api.meta(signal) });
}

/** Retained scans; refreshes every few seconds while any of them is still running. */
export function useScans(params: ScanListParams = {}) {
  return useQuery({
    queryKey: queryKeys.scans(params),
    queryFn: ({ signal }) => api.listScans(params, signal),
    placeholderData: keepPreviousData,
    refetchInterval: (q) =>
      q.state.data?.items.some((s) => s.status === 'QUEUED' || s.status === 'RUNNING') ? 3000 : false,
  });
}

/** Findings of a finished scan, filtered on the server. */
export function useFindings(scanId: string, filters: FindingFilters, enabled = true) {
  return useQuery({
    queryKey: queryKeys.findings(scanId, filters),
    queryFn: ({ signal }) => api.findings(scanId, filters, signal),
    placeholderData: keepPreviousData,
    enabled,
  });
}

export function useFinding(scanId: string, findingId: number) {
  return useQuery({
    queryKey: queryKeys.finding(scanId, findingId),
    queryFn: ({ signal }) => api.finding(scanId, findingId, signal),
    enabled: Number.isInteger(findingId) && findingId >= 0,
  });
}
