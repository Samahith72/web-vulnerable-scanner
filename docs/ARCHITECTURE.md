## Overview

The scanner is a Spring Boot 4.1 application (Java 21) with a React dashboard served
from the same jar. A scan is a pipeline that runs in the background; the API returns as
soon as the scan is queued, and clients poll its progress:

```
React dashboard (frontend/) ── polls GET /api/scans/{id} every second while running
        │
POST /api/scans {"targetName": "demo"} → 202 {id, status: "QUEUED"}
        │
        ▼
    ScanService.submit
        ├── TargetRegistry   → resolves the name on the allow-list (else 400)
        ├── ScanGuard.admit  → rate limit (429) + an in-flight slot (else 503)
        ├── ScanStore        → keeps the ScanRun (QUEUED)
        └── virtual-thread executor
                │
            ScanService.execute
                ├── ScanGuard.awaitRunSlot → at most 2 scans RUNNING at once
                │   ScanRun records phase, pages visited and findings as they happen
                │
                │   one ScanHttpClient per scan (own CookieManager, UrlPolicy)
                ├── LOGIN    DvwaAuthenticator → optional login
                ├── HEADERS  HeaderChecker     → HTTP security headers
                ├── CRAWL    Crawler           → pages and forms (keeps the session)
                ├── XSS      XssChecker        → reflected XSS in forms
                ├── CSRF     CsrfChecker       → POST forms without a token
                ├── JS       JsLibraryChecker  → vulnerable / end-of-life JS libraries
                └── COMPLETED | FAILED | TIMED_OUT

GET /api/scans/{id}          → ScanSnapshot → DtoMapper → ScanDto (JSON)
GET /api/scans/{id}/report   → ScanReport   → ReportRenderer (Thymeleaf HTML)
```

Every check returns findings in the same shape (`check/Finding.java`):

```java
record Finding(
        String check,          // "Reflected XSS"
        Severity severity,     // HIGH, MEDIUM, LOW, ERROR (JSON: "High", ...)
        String owasp,          // "A03:2021 Injection"
        String url,            // where it was found
        String description,    // what was found and why it matters
        String recommendation) // how to fix it
```

Findings are sorted High → Medium → Low → Error in the report and the JSON.

---

## Packages

### `target`: the allow-list
`TargetRegistry` holds the targets from `scanner.targets` (name, url, `auth: none|dvwa`,
optional credentials and `exclude-paths`). A scan request carries only a target name;
anything not on the list is rejected with `400`. The demo target has no URL in
configuration: it resolves to `http://127.0.0.1:<actual port>/demo/` when the scan runs.

### `http`: policy and client
`UrlPolicy` decides whether one URL may be requested:

1. http(s) only, no user-info;
2. same scheme, host and port as the target;
3. inside the target's path prefix (the directory of its URL), after normalizing
   `..` segments; encoded dots and slashes are refused;
4. the host must resolve only to public addresses. Loopback, RFC 1918, link-local
   (including the `169.254.169.254` metadata address), CGNAT, unique-local IPv6,
   NAT64-embedded private IPv4 and reserved ranges are blocked. The demo target may use
   loopback and nothing else private; `scanner.allow-private-networks` is a
   local-development opt-in for DVWA.

`ScanHttpClient` wraps `java.net.http.HttpClient`:

- a new `CookieManager` per scan: the DVWA login session is used by every later request
  and is never shared between scans;
- `Redirect.NEVER`: redirects are followed by hand (at most 5), and a `Location`
  outside the policy is not followed;
- `UrlPolicy.check` before every request; connect, request and whole-scan timeouts;
  response bodies capped at 2 MB.
- the same address rule at connect time: `ScanAddressGuard` attaches the policy's rule to
  the threads doing a request (the caller, and the client's executor), and
  `ScanInetAddressResolverProvider`, registered in
  `META-INF/services/java.net.spi.InetAddressResolverProvider`, rejects any lookup whose
  answer it forbids. This closes DNS rebinding between the policy's lookup and the
  client's. Lookups outside a scan are untouched, and `ScanService` refuses to start if the
  JDK did not load the provider.

### `check`: the scanner modules

**HeaderChecker** (A05). Fetches the target and reports missing
`Content-Security-Policy`, `X-Frame-Options`, `X-Content-Type-Options`,
`Referrer-Policy`, and `Strict-Transport-Security` (HSTS on https targets only).
An unreachable target produces one `Error` finding.

**DvwaAuthenticator.** Reads the `user_token` CSRF field from `login.php`, posts the
credentials with it, and checks that DVWA did not send the browser back to `login.php`.

**Crawler.** Breadth-first from the target URL, parsing HTML with Jsoup. It follows
`<a href>` links that pass `UrlPolicy.inScope`, skips logout/sign-out links and
`exclude-paths`, and stops at `scanner.max-pages` (30). Forms are recorded with the URL
that actually served the page, so relative actions resolve correctly after a redirect.
Static HTML only: single-page apps that render with JavaScript show up as an empty shell.

**XssChecker** (A03). Puts `<script>xss_<16 random hex></script>` into every text-like
field of each form and flags the form if the exact string comes back. The marker is new
for each scan. Form actions resolve against the page the form is on. Anti-CSRF token
values are kept so the submission is valid. Forms with password fields, logout actions
and excluded paths are not submitted. A form repeated on many pages is submitted once.

**CsrfChecker** (A01). Flags POST forms with no field named like a CSRF token
(`csrf_token`, `_csrf`, `user_token`, `authenticity_token`, ..., or a hidden field
containing "csrf" or "token"). GET forms are skipped.

**JsLibraryChecker** (A06). Reads library names and versions from `<script src>` file
names (`jquery-1.12.4.min.js`) and CDN paths (`/jquery/1.12.4/`, `bootstrap@4.1.0/`),
and looks them up in `src/main/resources/js-vulnerabilities.json`. The database stores
version **ranges** and name **aliases**:

| Library (aliases) | Advisory | Affected |
|---|---|---|
| jQuery | CVE-2020-11022, CVE-2020-11023 | < 3.5.0 |
| | CVE-2019-11358 | < 3.4.0 |
| | CVE-2015-9251 | < 3.0.0 |
| | CVE-2012-6708 | < 1.9.0 |
| Bootstrap (`bootstrap.bundle`) | CVE-2019-8331 | < 3.4.1, and 4.0.0 to < 4.3.1 |
| | CVE-2018-14040 | < 3.4.0, and 4.0.0 to < 4.1.2 |
| AngularJS (`angular`, `angular.js`) | CVE-2020-7676 | < 1.8.0 |
| | End of life (31 Dec 2021) | every 1.x version |

One finding per library version lists every matching CVE. AngularJS also gets a separate
Medium "End-of-life JS Library" finding. The AngularJS entry applies only below 2.0.0, so
modern Angular is not mistaken for it. To add a library, add an entry to the JSON file.

### `scan`
`ScanService.submit` validates the request, asks `ScanGuard` for admission, stores a new
`ScanRun` and hands it to a virtual-thread executor. `ScanGuard` enforces a sliding-window
rate limit per client (5 scans per 10 minutes) and two caps: scans in flight (running
plus queued, 2 + `max-queued-scans` 4) and scans running at once (2). A refused scan does
not count against the rate limit.

`ScanRun` is the mutable, thread-safe record of one scan: status (`QUEUED`, `RUNNING`,
`COMPLETED`, `FAILED`, `TIMED_OUT`), the current `ScanPhase`, pages visited and findings
so far. The checks write to it as they go (the crawler reports each page through a
callback). Readers take an immutable `ScanSnapshot`, so the API never sees a half-updated
scan. `ScanStore` keeps the last 50 runs in memory, newest first.

A scan whose target is blocked by the URL policy ends `FAILED` with a "Scan Policy"
finding; one that runs out of its 90 s budget ends `TIMED_OUT` with the findings it had.
`ScanProfile` has `QUICK` (today's checks) and `FULL`, which is refused until the scan
engine upgrade.

### `report`
`ReportRenderer` renders `templates/report.html`. The template uses only `th:text`, so
every value, including reflected payloads and URLs from the target, is HTML-escaped.
Styles come from `/css/app.css` because the CSP forbids inline styles.

### `web`
- `ScanApiController` (`/api/scans/**`) and `MetaApiController` (`/api/targets`,
  `/api/meta`): the JSON API documented in [API.md](API.md). `ApiErrorHandler` maps
  errors to 400/404/409/415/429/503 with an `{"error": …}` body and `Retry-After`.
- `web.dto`: the JSON shapes as records (`ScanDto`, `FindingDto`, `ScanSummaryDto`,
  `PageDto`, …) built by `DtoMapper`. Domain types never reach Jackson, so the API can stay
  stable while the scan engine changes. Finding ids are their discovery index within a
  scan; OWASP strings are split into id, name and an owasp.org link.
- `SpaController`: forwards client-side routes (`/scans/…`, `/history`, …) to
  `index.html`, so reloads and shared links work. `/api`, `/actuator`, `/demo`, `/error`,
  `/assets` and any path with a file extension are never forwarded.
- `WebConfig`: hashed files under `/assets/` are cached for a year; `index.html` is
  `no-cache`, so a deploy is picked up on the next load.
- `SecurityHeadersFilter`: CSP, `X-Frame-Options`, `nosniff` and `Referrer-Policy` on
  every response except `/demo/**`.
- `ClientIpResolver`: the client key for rate limiting: the TCP peer, or, behind
  `trusted-proxy-hops` proxies that append to `client-ip-header`, the entry that many places
  from the right. Logged at DEBUG.

### `demo`
`DemoController` is a small, deliberately vulnerable shop: `/demo/search` reflects `q`
unescaped, `/demo/contact` has a POST form without a token, every page loads
`jquery-1.12.4.min.js` (a stub, not jQuery), there are no security headers, and there are
links to `/demo/logout`, to `/` and to an external site to exercise the crawler's
rules. `DemoLoopbackFilter` returns 404 unless `request.getRemoteAddr()` is a loopback
address; `server.forward-headers-strategy=none` keeps proxy headers from changing that
value. `scanner.demo-latency` (default 0, at most 2 s) delays each demo response; the
Playwright tests use it so a demo scan lasts long enough to watch.

---

## Frontend

The dashboard in [`frontend/`](../frontend/) is a React 19 single-page app in strict
TypeScript, built by Vite. `frontend-maven-plugin` installs a pinned Node into
`frontend/node`, runs `npm ci` and `npm run build` during `mvn package` (and Vitest during
`mvn test`), and Vite writes the bundle to `target/classes/static`, so it ships inside the
jar. Node is never needed at runtime.

| Layer | Contents |
|---|---|
| `api/` | `types.ts` mirrors the DTOs; `client.ts` is a small `fetch` wrapper that turns error bodies and `Retry-After` into an `ApiError`; `queries.ts` holds the TanStack Query hooks and cache keys |
| `hooks/` | `useScanProgress` (below), `useStartScan` (start, then open the progress page; toasts for rate limits and a busy scanner), `useTheme`, `useElapsed` |
| `components/` | layout shell, `FindingsTable` (sortable), `ScanTable`, `PhaseStepper`, badges, toasts, CSS-only tooltip, Recharts charts |
| `pages/` | Dashboard, New scan, Scan (live progress or result), Finding, History, About; each loaded on demand |

**Live progress.** `useScanProgress(id)` is the only code that knows how updates arrive.
It polls `GET /api/scans/{id}` (and the live findings) every second while the scan is
`QUEUED` or `RUNNING` and stops when it finishes. Pages only see
`{scan, findings, live}`. When the backend gains server-sent events, the hook's insides
can become an `EventSource` that writes into the same query cache, with no page changes.
Live findings use their own cache key, so a list fetched mid-scan is never mistaken for
the final one.

**Filters in the URL.** The scan page keeps severity, OWASP category and search in the
query string (`?severity=High&q=search`), so a filtered view can be reloaded or shared.
Filtering happens on the server (`/findings?severity=…`).

**Untrusted text.** URLs, payloads and descriptions come from the scanned site. They are
rendered only as React text; ESLint forbids `dangerouslySetInnerHTML`, `innerHTML` and
`insertAdjacentHTML`; affected URLs are shown in `<code>`, never as links. Tests check
that a `<script>` payload appears as text.

**Content-Security-Policy.** The policy is `default-src 'none'; script-src 'self';
style-src 'self'; img-src 'self' data:; font-src 'self'; connect-src 'self';
form-action 'self'; frame-ancestors 'none'; base-uri 'none'`. `index.html` has no inline
script or style; Inter and JetBrains Mono are bundled from Fontsource; charts are styled
through SVG attributes. Playwright fails on any violation, collected from both console
errors and `securitypolicyviolation` events.

**Accessibility.** Semantic landmarks and a skip link, `aria-sort` on sortable columns,
`aria-pressed` on filter chips, `aria-live` for progress and toasts, a text table or
legend behind every chart, and `prefers-reduced-motion`. The Playwright suite runs axe on
every page and fails on serious or critical WCAG 2.1 AA issues, in both themes.

**Tests.** Vitest and Testing Library cover hooks, components and pages against an MSW
fake of the API (`src/test/server.ts`). Playwright (`e2e/`) runs against the packaged
jar: a demo scan from the dashboard through progress, result, the High filter, a finding
and the JSON download. The `screenshots` project regenerates `docs/screenshots/`.

---

## Changes from the Python version

| Python behavior | Spring Boot version |
|---|---|
| `report.py` inserted findings into HTML unescaped, so the report contained the live XSS payload | Thymeleaf `th:text` escapes everything (`ReportRendererTest.Escaping`) |
| `crawl()` used plain `requests.get`, ignoring the DVWA session | One `ScanHttpClient` with a per-scan `CookieManager` for login, crawl and checks |
| `xss_check` resolved form actions against `base_url` | Resolved against the page the form is on |
| The regex yielded `angular` but the database key was `angularjs` | Aliases in the JSON database |
| Exact-version CVE dictionary (missed unlisted releases) | Version ranges in `js-vulnerabilities.json` |
| Fixed `xss_test_payload` marker | Random marker per scan |
| HSTS flagged on plain http | Only on https targets |
| Logout links crawled | Skipped, along with `exclude-paths` |
| Crawler limited only by domain | Limited to the target's origin and path prefix |
| Target hard-coded in `main.py` | Allow-listed targets in configuration |
| Script `src` resolved against the site root | Resolved against the page |

The original Python code is in the git history (last commit before the port: `3de356d`).
