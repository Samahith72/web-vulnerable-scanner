/**
 * Mirrors of the backend DTOs (src/main/java/.../web/dto), documented in docs/API.md.
 * Keep the two in step: the UI depends only on these types, never on backend internals.
 */

export type Severity = 'High' | 'Medium' | 'Low' | 'Error';
export type ScanStatus = 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'FAILED' | 'TIMED_OUT';
export type ScanPhase = 'LOGIN' | 'HEADERS' | 'CRAWL' | 'XSS' | 'CSRF' | 'JS';
export type ScanProfile = 'QUICK' | 'FULL';

export interface Owasp {
  id: string;
  name: string;
  url: string;
}

export interface OwaspCount {
  id: string;
  name: string;
  count: number;
}

export interface SeverityCounts {
  high: number;
  medium: number;
  low: number;
  error: number;
}

/** Reserved for the scan engine upgrade; always null for now. */
export interface Evidence {
  request: string | null;
  response: string | null;
}

/**
 * A finding. `url` and `description` may contain text from the scanned site (including XSS
 * payloads): render them as text only, and never turn `url` into a link.
 */
export interface Finding {
  id: number;
  check: string;
  severity: Severity;
  owasp: Owasp | null;
  cwe: string | null;
  url: string | null;
  /** `url` for display: relative to the target (e.g. /demo/search) for the demo site. */
  displayUrl: string | null;
  description: string;
  recommendation: string;
  evidence: Evidence | null;
}

export interface Progress {
  phase: ScanPhase | null;
  pagesVisited: number;
  findingsSoFar: number;
}

export interface Scan {
  id: string;
  targetName: string;
  profile: ScanProfile;
  plannedPhases: ScanPhase[];
  status: ScanStatus;
  progress: Progress;
  queuedAt: string;
  startedAt: string | null;
  finishedAt: string | null;
  durationMillis: number | null;
  formsFound: number;
  pagesCrawled: string[];
  severityCounts: SeverityCounts;
  owaspCounts: OwaspCount[];
  error: string | null;
  /** Null until the scan has finished. */
  findings: Finding[] | null;
}

export interface ScanSummary {
  id: string;
  targetName: string;
  profile: ScanProfile;
  status: ScanStatus;
  phase: ScanPhase | null;
  queuedAt: string;
  startedAt: string | null;
  finishedAt: string | null;
  durationMillis: number | null;
  pagesVisited: number;
  totalFindings: number;
  severityCounts: SeverityCounts;
  owaspCounts: OwaspCount[];
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface Target {
  name: string;
  description: string;
  demo: boolean;
}

export interface Meta {
  version: string;
  startedAt: string;
  uptimeSeconds: number;
  retainedScans: number;
  maxRetainedScans: number;
  maxPagesPerScan: number;
  rateLimit: { maxScans: number; windowSeconds: number };
  profiles: { name: ScanProfile; available: boolean }[];
}

export interface ScanAccepted {
  id: string;
  status: ScanStatus;
}

export interface FindingFilters {
  severity?: Severity[];
  owasp?: string;
  q?: string;
}

export interface ScanListParams {
  page?: number;
  size?: number;
  target?: string;
  status?: ScanStatus;
}

export const FINAL_STATUSES: readonly ScanStatus[] = ['COMPLETED', 'FAILED', 'TIMED_OUT'];

export function isFinished(status: ScanStatus): boolean {
  return FINAL_STATUSES.includes(status);
}
