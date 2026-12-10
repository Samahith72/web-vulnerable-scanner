## Overview

The scanner is a Spring Boot 4.1 application (Java 21). A scan is a pipeline that
runs inside one request:

```
POST /api/scans {"targetName": "demo"}        POST /scans (UI form)
        │                                              │
        └──────────────► ScanService ◄─────────────────┘
                            │
                            ├── TargetRegistry   → resolves the name on the allow-list
                            ├── ScanGuard        → rate limit + concurrency slot
                            │
                            │   one ScanHttpClient per scan (own CookieManager, UrlPolicy)
                            ├── DvwaAuthenticator → optional login
                            ├── HeaderChecker     → HTTP security headers
                            ├── Crawler           → pages and forms (keeps the session)
                            ├── XssChecker        → reflected XSS in forms
                            ├── CsrfChecker       → POST forms without a token
                            ├── JsLibraryChecker  → vulnerable / end-of-life JS libraries
                            │
                            └── ScanStore         → last 50 reports in memory
                                     │
                     ReportRenderer (Thymeleaf) → GET /api/scans/{id}/report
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
`ScanService` runs the pipeline. `ScanGuard` enforces a sliding-window rate limit per
client (5 scans per 10 minutes) and a global cap of 2 concurrent scans; refused scans do
not count against the limit. `ScanStore` keeps the last 50 reports in memory.

### `report`
`ReportRenderer` renders `templates/report.html`. The template uses only `th:text`, so
every value, including reflected payloads and URLs from the target, is HTML-escaped.
Styles come from `/css/app.css` because the CSP forbids inline styles.

### `web`
- `ScanApiController`: the JSON API (`/api/targets`, `/api/scans`, `/api/scans/{id}`,
  `/api/scans/{id}/report`), with `ApiErrorHandler` mapping errors to 400/404/415/429/503.
- `UiController`: the dropdown form at `/`. A cross-origin `Origin` header is refused,
  since the app has no sessions to hang a CSRF token on.
- `SecurityHeadersFilter`: CSP, `X-Frame-Options`, `nosniff` and `Referrer-Policy` on
  every response except `/demo/**`.
- `ClientIpResolver`: the client key for rate limiting (TCP peer, or the right-most entry
  of a configured proxy header).

### `demo`
`DemoController` is a small, deliberately vulnerable shop: `/demo/search` reflects `q`
unescaped, `/demo/contact` has a POST form without a token, every page loads
`jquery-1.12.4.min.js` (a stub, not jQuery), there are no security headers, and there are
links to `/demo/logout`, to `/` and to an external site to exercise the crawler's
rules. `DemoLoopbackFilter` returns 404 unless `request.getRemoteAddr()` is a loopback
address; `server.forward-headers-strategy=none` keeps proxy headers from changing that
value.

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
