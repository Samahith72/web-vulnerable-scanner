import type {
  Finding,
  FindingFilters,
  Meta,
  Page,
  Scan,
  ScanAccepted,
  ScanListParams,
  ScanProfile,
  ScanSummary,
  Target,
} from './types';

/** An error response from the API, with the server's message and retry hint. */
export class ApiError extends Error {
  readonly status: number;
  readonly retryAfterSeconds: number | null;

  constructor(status: number, message: string, retryAfterSeconds: number | null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.retryAfterSeconds = retryAfterSeconds;
  }

  get isRateLimited(): boolean {
    return this.status === 429;
  }

  get isBusy(): boolean {
    return this.status === 503;
  }

  get isNotFound(): boolean {
    return this.status === 404;
  }
}

interface ErrorBody {
  error?: string;
  retryAfterSeconds?: number;
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  let response: Response;
  try {
    const headers = new Headers(init.headers);
    if (!headers.has('Accept')) headers.set('Accept', 'application/json');
    response = await fetch(path, { ...init, headers, credentials: 'same-origin' });
  } catch {
    throw new ApiError(0, 'Cannot reach the scanner. Check your connection.', null);
  }
  if (!response.ok) {
    let body: ErrorBody = {};
    try {
      body = (await response.json()) as ErrorBody;
    } catch {
      // not JSON: keep the defaults
    }
    const header = Number(response.headers.get('Retry-After'));
    const retry = body.retryAfterSeconds ?? (Number.isFinite(header) && header > 0 ? header : null);
    throw new ApiError(response.status, body.error ?? `Request failed (HTTP ${response.status})`, retry);
  }
  return (await response.json()) as T;
}

function query(params: Record<string, string | number | undefined>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== '') search.set(key, String(value));
  }
  const s = search.toString();
  return s ? `?${s}` : '';
}

const id = (value: string) => encodeURIComponent(value);

export const api = {
  targets: (signal?: AbortSignal) => request<Target[]>('/api/targets', signal ? { signal } : {}),

  meta: (signal?: AbortSignal) => request<Meta>('/api/meta', signal ? { signal } : {}),

  listScans: (params: ScanListParams = {}, signal?: AbortSignal) =>
    request<Page<ScanSummary>>(
      `/api/scans${query({ page: params.page, size: params.size, target: params.target, status: params.status })}`,
      signal ? { signal } : {},
    ),

  scan: (scanId: string, signal?: AbortSignal) =>
    request<Scan>(`/api/scans/${id(scanId)}`, signal ? { signal } : {}),

  findings: (scanId: string, filters: FindingFilters = {}, signal?: AbortSignal) =>
    request<Finding[]>(
      `/api/scans/${id(scanId)}/findings${query({
        severity: filters.severity?.join(','),
        owasp: filters.owasp,
        q: filters.q,
      })}`,
      signal ? { signal } : {},
    ),

  finding: (scanId: string, findingId: number, signal?: AbortSignal) =>
    request<Finding>(`/api/scans/${id(scanId)}/findings/${findingId}`, signal ? { signal } : {}),

  startScan: (targetName: string, profile: ScanProfile = 'QUICK') =>
    request<ScanAccepted>('/api/scans', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ targetName, profile }),
    }),
};

/** Same-origin URLs for the export buttons. */
export const exportUrls = {
  htmlReport: (scanId: string) => `/api/scans/${id(scanId)}/report`,
  json: (scanId: string) => `/api/scans/${id(scanId)}`,
};
