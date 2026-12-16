# API

JSON over HTTP, served under `/api`. All responses carry the scanner's security headers.
Times are ISO-8601 UTC strings; durations are milliseconds. The DTOs are Java records in
[`web/dto`](../src/main/java/com/samahith/scanner/web/dto/); the frontend mirrors them in
[`frontend/src/api/types.ts`](../frontend/src/api/types.ts).

Scans run **asynchronously**: `POST /api/scans` returns `202` with an id, and clients poll
`GET /api/scans/{id}` (the UI polls once a second) until the status is final.

| Method | Path | Success | Errors |
|---|---|---|---|
| `POST` | `/api/scans` | `202` [ScanAccepted](#scanaccepted) | `400` unknown target or profile, bad body · `415` not JSON · `429` rate-limited · `503` busy |
| `GET` | `/api/scans?page=&size=&target=&status=` | `200` [Page](#page)<[ScanSummary](#scansummary)> | `400` bad paging |
| `GET` | `/api/scans/{id}` | `200` [Scan](#scan) | `404` |
| `GET` | `/api/scans/{id}/findings?severity=&owasp=&q=` | `200` [Finding](#finding)[] | `404` |
| `GET` | `/api/scans/{id}/findings/{findingId}` | `200` [Finding](#finding) | `404` |
| `GET` | `/api/scans/{id}/report` | `200` HTML report | `404` · `409` not finished |
| `GET` | `/api/targets` | `200` [Target](#target)[] | |
| `GET` | `/api/meta` | `200` [Meta](#meta) | |

Every error has the body [Error](#error).

---

## Scan lifecycle

```
QUEUED ──► RUNNING ──► COMPLETED
                  ├──► TIMED_OUT   (time budget reached; partial results)
                  └──► FAILED      (target blocked by policy, unexpected error)
```

While `RUNNING`, `progress.phase` moves through `LOGIN` (targets with `auth` only),
`HEADERS`, `CRAWL`, `XSS`, `CSRF`, `JS`. `progress.pagesVisited` grows during `CRAWL`, and
`progress.findingsSoFar` grows as each phase completes.

Admission: each client may start 5 scans per 10 minutes (`429`). 2 scans run at once and 4
more may wait as `QUEUED`; beyond that the scanner is busy (`503`). Both responses carry a
`Retry-After` header and `retryAfterSeconds` in the body.

The last 50 scans are kept in memory. History resets when the application restarts.

---

## Endpoints

### `POST /api/scans`

```json
{ "targetName": "demo", "profile": "QUICK" }
```

`targetName` must be the name of a configured target (see `/api/targets`); there is no way
to pass a URL. `profile` is optional: `QUICK` (default). `FULL` is reserved for the scan engine
upgrade and returns `400` for now.

```http
HTTP/1.1 202 Accepted
Location: /api/scans/5b0c…

{ "id": "5b0c…", "status": "QUEUED" }
```

### `GET /api/scans`

Retained scans, newest first. `page` is 0-based (default 0), `size` 1–100 (default 20).
Optional filters: `target` (exact name), `status` (case-insensitive).

### `GET /api/scans/{id}`

The scan's status, live progress and summary. `findings` is `null` while the scan runs and
the full list, sorted by severity, once it has finished. For live results while it runs, use
`/findings`.

### `GET /api/scans/{id}/findings`

Findings so far, sorted by severity (High → Error), then by id. Filters combine:

| Parameter | Example | Matches |
|---|---|---|
| `severity` | `High,Medium` | any of the listed severities, case-insensitive |
| `owasp` | `A03` or `A03:2021` | category id prefix |
| `q` | `search` | case-insensitive text in check, URL or description |

### `GET /api/scans/{id}/findings/{findingId}`

One finding. Finding ids are the order in which findings were discovered, so they stay stable
while the scan runs and after it finishes.

### `GET /api/scans/{id}/report`

The finished scan as a standalone HTML page (the "HTML report" export). `409` while running.

### `GET /api/targets`

Names, descriptions and whether the target is the built-in demo. Target URLs and credentials
are never exposed.

### `GET /api/meta`

Version, start time, uptime, retained scans, limits and profiles.

---

## Types

### ScanAccepted
| Field | Type | |
|---|---|---|
| `id` | uuid | |
| `status` | string | always `QUEUED` |

### Scan
| Field | Type | |
|---|---|---|
| `id` | uuid | |
| `targetName` | string | |
| `profile` | string | `QUICK` |
| `plannedPhases` | string[] | phases this scan goes through, in order; `LOGIN` only for targets with auth |
| `status` | string | `QUEUED`, `RUNNING`, `COMPLETED`, `FAILED`, `TIMED_OUT` |
| `progress` | [Progress](#progress) | |
| `queuedAt` | time | |
| `startedAt` | time \| null | null while queued |
| `finishedAt` | time \| null | |
| `durationMillis` | number \| null | elapsed so far while running |
| `formsFound` | number | |
| `pagesCrawled` | string[] | URLs fetched by the crawler |
| `severityCounts` | [SeverityCounts](#severitycounts) | |
| `owaspCounts` | [OwaspCount](#owaspcount)[] | ordered by category id |
| `error` | string \| null | reason for `FAILED` |
| `findings` | [Finding](#finding)[] \| null | null until finished |

### Progress
| Field | Type | |
|---|---|---|
| `phase` | string \| null | `LOGIN`, `HEADERS`, `CRAWL`, `XSS`, `CSRF`, `JS`; null while queued |
| `pagesVisited` | number | |
| `findingsSoFar` | number | |

### ScanSummary
`id`, `targetName`, `profile`, `status`, `phase`, `queuedAt`, `startedAt`, `finishedAt`,
`durationMillis`, `pagesVisited`, `totalFindings`, `severityCounts`, `owaspCounts`, with the
same meanings as in [Scan](#scan).

### Finding
| Field | Type | |
|---|---|---|
| `id` | number | stable within the scan |
| `check` | string | e.g. `Reflected XSS` |
| `severity` | string | `High`, `Medium`, `Low`, `Error` |
| `owasp` | [Owasp](#owasp) \| null | null for `Error` findings |
| `cwe` | string \| null | null until the scan engine upgrade |
| `url` | string \| null | affected URL |
| `displayUrl` | string \| null | `url` for display: relative to the target (e.g. `/demo/search?q=…`) for demo-target findings, otherwise the same as `url` |
| `description` | string | |
| `recommendation` | string | |
| `evidence` | [Evidence](#evidence) \| null | null until the scan engine upgrade |

`url`, `displayUrl` and `description` can contain text taken from the scanned site, including the XSS
payload. Clients must render them as text and must not turn `url` or `displayUrl` into a link.

### Owasp
`{ "id": "A03:2021", "name": "Injection", "url": "https://owasp.org/Top10/A03_2021-Injection/" }`

### OwaspCount
`{ "id": "A03:2021", "name": "Injection", "count": 1 }`

### SeverityCounts
`{ "high": 3, "medium": 4, "low": 0, "error": 0 }`

### Evidence
`{ "request": "…", "response": "…" }`. Reserved; always null for now.

### Page
`{ "items": [...], "page": 0, "size": 20, "totalItems": 42, "totalPages": 3 }`

### Target
`{ "name": "demo", "description": "Built-in deliberately vulnerable demo site", "demo": true }`

### Meta
```json
{
  "version": "2.0.0",
  "startedAt": "2026-12-10T10:00:00Z",
  "uptimeSeconds": 3600,
  "retainedScans": 12,
  "maxRetainedScans": 50,
  "maxPagesPerScan": 30,
  "rateLimit": { "maxScans": 5, "windowSeconds": 600 },
  "profiles": [ { "name": "QUICK", "available": true }, { "name": "FULL", "available": false } ]
}
```

### Error
`{ "error": "Too many scans from this address. Try again in 591 seconds.", "retryAfterSeconds": 591 }`
(`retryAfterSeconds` only for `429` and `503`).
