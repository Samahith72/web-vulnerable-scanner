# Web Vulnerability Scanner

A learning-focused web application vulnerability scanner built with Spring Boot and a
React dashboard, mapped to the OWASP Top 10 (2021). It ships with a deliberately
vulnerable demo site, so a scan works right away with nothing else installed.

![Dashboard](docs/screenshots/dashboard.png)

> **For educational use only.** Only scan applications you own or intentionally
> vulnerable targets such as DVWA. The scanner can only scan targets that the
> server's configuration lists, and it refuses private and cloud-metadata addresses.

Version 2.0 is a port of the original Python scanner (still in the git history,
up to commit `3de356d`) to Java 21 and Spring Boot 4.1.

---

## Features

- Security header checker (OWASP A05:2021)
- Crawler with form extraction that keeps the login session
- Reflected XSS detection with a random marker per scan (OWASP A03:2021)
- CSRF token detection on POST forms (OWASP A01:2021)
- Outdated and end-of-life JavaScript library detection from version ranges (OWASP A06:2021)
- React dashboard: KPIs and charts, live scan progress, filterable findings, finding
  details, history, dark and light themes
- Asynchronous JSON API ([docs/API.md](docs/API.md)) and a printable HTML report
- DVWA login support
- Built-in vulnerable demo site at `/demo/`, served only to the scanner itself

---

## Run it

Requirements: Java 21 and Maven 3.9+ (or only Docker). Maven downloads its own copy
of Node into `frontend/node` to build the dashboard; nothing needs to be installed
globally.

```bash
git clone https://github.com/Samahith72/web-vulnerable-scanner.git
cd web-vulnerable-scanner
mvn package -DskipTests
java -jar target/web-vulnerable-scanner.jar
```

Open <http://localhost:8080> and click **Run demo scan**.

With Docker:

```bash
docker build -t web-vulnerable-scanner .
docker run --rm -p 8080:8080 web-vulnerable-scanner
```

The server listens on `$PORT` (default 8080).

### Work on the dashboard

The React app lives in [`frontend/`](frontend/). Run the backend, then Vite's dev server,
which proxies `/api` to it and reloads on save:

```bash
mvn spring-boot:run -Dspring-boot.run.arguments=--scanner.demo-latency=150ms   # terminal 1
cd frontend && export PATH="$PWD/node:$PATH"                                   # terminal 2
npm run dev        # http://localhost:5173
```

`--scanner.demo-latency` slows the built-in demo site so the live progress view is
visible; leave it off otherwise. For a backend-only build, skip the frontend with
`mvn verify -Dskip.npm -Dskip.installnodenpm`.

### API

Scans run in the background: `POST` returns `202` with an id, and the client polls the
scan until it finishes. The full reference, with every type and error, is in
[docs/API.md](docs/API.md).

```bash
curl -X POST http://localhost:8080/api/scans \
     -H 'Content-Type: application/json' -d '{"targetName": "demo"}'
# {"id":"3f2a…","status":"QUEUED"}

curl http://localhost:8080/api/scans/3f2a…                      # status, progress, findings when done
curl 'http://localhost:8080/api/scans/3f2a…/findings?severity=High'
open http://localhost:8080/api/scans/3f2a…/report                # HTML report
```

| Method and path | Result |
|---|---|
| `POST /api/scans` `{"targetName", "profile"?}` | `202` `{id, status: "QUEUED"}`. `400` for an unknown target or profile, `429` when rate-limited, `503` when the scanner is busy |
| `GET /api/scans?page=&size=&target=&status=` | Scan summaries, newest first |
| `GET /api/scans/{id}` | Status, progress and summary; findings once finished |
| `GET /api/scans/{id}/findings?severity=&owasp=&q=` | Filtered findings |
| `GET /api/scans/{id}/findings/{findingId}` | One finding |
| `GET /api/scans/{id}/report` | HTML report (`409` while running) |
| `GET /api/targets` | Target names and descriptions (never URLs or credentials) |
| `GET /api/meta` | Version, uptime, retained scans, limits |
| `GET /actuator/health` | Health check |

The last 50 scans are kept in memory; nothing is written to disk, and history resets
when the server restarts.

> **Scan history is shared.** There are no user accounts yet, so everyone who opens a
> public instance sees the same dashboard and history, including scans started by other
> visitors. Results only ever concern the configured targets, never anyone's own sites.
> Per-user accounts and private history are planned for Phase 5.

### Configure targets

Targets live in [`application.yml`](src/main/resources/application.yml) under
`scanner.targets`. To replace the list without rebuilding, use an external config file
(`--spring.config.additional-location=file:targets.yml`) or `SPRING_APPLICATION_JSON`.
A list set this way replaces the default list, so include `demo` again if you want it.

```yaml
scanner:
  targets:
    - name: demo
      demo: true
      description: Built-in deliberately vulnerable demo site
    - name: my-lab
      url: https://lab.example.com/app/
      auth: none            # none | dvwa
      description: My own test app
```

The crawler stays inside the directory of `url` (`/app/` above) on the same
scheme, host and port.

### Scan DVWA locally

Start DVWA with the `compose.yml` from the
[DVWA repository](https://github.com/digininja/DVWA) (it listens on port 4280).
DVWA runs on a private address, which the scanner refuses by default. For
local development only, opt in with `scanner.allow-private-networks=true`:

```yaml
scanner:
  allow-private-networks: true   # local development only
  targets:
    - name: dvwa
      url: http://localhost:4280/
      auth: dvwa
      username: admin
      password: password
      # Pages that reset the database, change settings or end the session:
      exclude-paths: [setup.php, security.php, logout.php, phpinfo.php, captcha]
```

Log in to DVWA once, create the database at `/setup.php` and set the security
level to **Low** before scanning.

---

## Test

```bash
mvn verify
```

This runs:

- **Backend:** unit tests (JUnit 5 with OkHttp MockWebServer), MockMvc tests for every
  API endpoint, and an end-to-end `@SpringBootTest` that starts the server on a random
  port and scans the demo site, expecting XSS, CSRF, JavaScript library and header
  findings. All 39 test cases of the Python version are ported; the others cover the
  SSRF policy, report escaping, rate limits, the SPA fallback and the bug fixes listed
  in [ARCHITECTURE.md](docs/ARCHITECTURE.md#changes-from-the-python-version).
- **Frontend:** `tsc --noEmit`, ESLint (which forbids `dangerouslySetInnerHTML` and raw
  HTML assignment), Prettier, the Vite build, and Vitest with Testing Library, using
  MSW to stand in for the API.

Browser tests run with Playwright against the packaged jar:

```bash
mvn package -DskipTests
cd frontend && export PATH="$PWD/node:$PATH"
npx playwright install chromium   # once
npm run e2e          # demo scan from the dashboard → progress → result → High filter
                     # → finding → JSON download; fails on any CSP violation or
                     # serious axe accessibility issue
npm run screenshots  # regenerates docs/screenshots/*.png
```

---

## Deploy

The scanner is designed to run on the public internet.

- **Image:** a multi-stage [`Dockerfile`](Dockerfile) builds the backend and the
  dashboard with Maven (Node exists only in the build stage) and runs on the Temurin 21
  JRE as a non-root user.
- **CI:** [`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs on pull requests
  and on pushes to `main` (so a pull request is tested once, not twice). Each run does
  `mvn verify` (backend and frontend), a Docker build and the Playwright suite, and
  uploads the Playwright report, failure traces and fresh screenshots as artifacts.
- **Publish:** on `main`, after the tests pass, CI pushes the image to
  `ghcr.io/samahith72/web-vulnerable-scanner` (tags `sha-<commit>` and `latest`), pulls it
  back by digest and smoke-tests it (health check, the dashboard, a demo scan), then calls
  the Render deploy hook with `?imgURL=ghcr.io/samahith72/web-vulnerable-scanner:sha-<commit>`.
- **Render:** [`render.yaml`](render.yaml) defines an image-backed web service: Render
  never builds the code itself, it runs the exact image CI tested. The health check is at
  `/actuator/health`, and auto-deploy is off, so only CI deploys.

One-time setup:

1. Merge to `main` once so CI publishes the first image (the deploy step is skipped
   until the secret below exists).
2. Make the image public so Render can pull it without credentials: on GitHub, open your
   profile → **Packages** → `web-vulnerable-scanner` → **Package settings** →
   **Change visibility** → **Public**. (To keep it private instead, add a GHCR registry
   credential in Render, using a GitHub token with `read:packages`, and select it on the
   service.)
3. In Render, create a Blueprint from this repository (it reads `render.yaml`).
4. Copy the service's deploy hook URL (Settings → Deploy Hook).
5. In GitHub, add it as the repository secret `RENDER_DEPLOY_HOOK_URL`
   (Settings → Secrets and variables → Actions).

To roll back, redeploy an earlier `sha-…` tag from the Render dashboard.

Dependabot ([`.github/dependabot.yml`](.github/dependabot.yml)) proposes weekly
updates for Maven, npm, GitHub Actions and the Docker base images.

---

## Safety model

A scanner on the internet could be turned against other people's sites or against the
network it runs in. These controls prevent that:

| Risk | Control |
|---|---|
| Scanning arbitrary sites | Only the targets in `scanner.targets` can be scanned. The UI offers target cards and the API accepts a target **name**, never a URL. `/api/targets` never returns URLs or credentials. |
| SSRF to internal services or cloud metadata | Every request, every redirect hop and every crawled link is checked by `UrlPolicy`. Loopback, private (RFC 1918), link-local (including `169.254.169.254`), carrier-grade NAT, unique-local IPv6 and other non-public addresses are blocked, as are user-info, non-http(s) schemes and encoded `../` tricks. |
| DNS rebinding | `UrlPolicy` checks a host's addresses, and Java's `HttpClient` resolves the host again when it connects. A JVM-wide `InetAddressResolverProvider` applies the same rule to that second lookup while a scan request is in flight, so a DNS server cannot answer with a public address first and `169.254.169.254` second. The app refuses to start if the provider is not installed. |
| Redirects off the target | Automatic redirects are off. The client follows them itself, re-checking each `Location` against the policy, and stops at 5 hops. |
| Crawling outside the target | Same scheme, host and port as the target, inside its path prefix, at most 30 pages. Logout links and configured `exclude-paths` are never requested. |
| Destructive form submissions | Forms with password fields are never submitted, so a scan cannot change the target's credentials. |
| Resource exhaustion | Connect (5 s), request (10 s) and per-scan (90 s) timeouts, a 2 MB cap per response, at most 2 concurrent scans, and 5 scans per client every 10 minutes. |
| The demo site being public | `/demo/**` is served only when the TCP peer (`request.getRemoteAddr()`) is loopback, which is only true for the scanner itself. `server.forward-headers-strategy=none` makes sure an `X-Forwarded-For` header cannot fake that. Everyone else gets a 404. |
| XSS in the scanner's own UI and report | The dashboard renders all target-provided text (URLs, payloads, descriptions) as React text; an ESLint rule forbids `dangerouslySetInnerHTML`. Affected URLs are shown as text, never as links to the target. The HTML report uses Thymeleaf `th:text`, which escapes HTML. |
| Clickjacking, sniffing, injected scripts on the scanner | Every scanner page sends a strict `Content-Security-Policy` (`default-src 'none'; script-src 'self'; style-src 'self'; …; frame-ancestors 'none'`, no inline scripts or styles, fonts self-hosted), `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff` and `Referrer-Policy: no-referrer`. The Playwright suite fails on any CSP violation. Only `/demo/**` omits these headers, on purpose. |

Known limits:

- **Shared history.** Until per-user accounts (Phase 5), all visitors see the same scans
  and history.
- **Rate limits behind a proxy.** With `scanner.rate-limit.client-ip-header` unset,
  all clients behind one proxy share a limit. `render.yaml` sets it to
  `X-Forwarded-For` with `scanner.rate-limit.trusted-proxy-hops: 1`: the client is the
  entry that many places from the right, the one the outermost trusted proxy appended;
  anything further left can be forged. Add a hop for each extra proxy (for example a CDN
  in front of Render), and only set the header when the app cannot be reached around the
  proxies. The header is used only for rate limiting, never for access control. Set
  `logging.level.com.samahith.scanner.web.ClientIpResolver=DEBUG` to see the resolved
  address for each scan request.
- **Same-host proxies.** If a reverse proxy runs on the same machine and connects over
  loopback, it would see the demo site. Render's proxy does not.

---

## Project structure

```
web-vulnerable-scanner/
├── Dockerfile
├── render.yaml
├── pom.xml
├── .github/
│   ├── dependabot.yml
│   └── workflows/ci.yml
├── docs/
│   ├── API.md                # the JSON API
│   ├── ARCHITECTURE.md
│   ├── OWASP_MAPPING.md
│   └── screenshots/          # dashboard (Playwright) and the Python phases
├── frontend/                 # React 19 + TypeScript + Vite dashboard
│   ├── src/
│   │   ├── api/              # DTO types, fetch client, TanStack Query hooks
│   │   ├── hooks/            # useScanProgress (polling, SSE-ready), useStartScan, theme
│   │   ├── components/       # layout, tables, badges, charts (Recharts), toasts
│   │   ├── pages/            # Dashboard, NewScan, Scan, Finding, History, About
│   │   └── test/             # MSW server, fixtures, render helper
│   └── e2e/                  # Playwright tests and screenshot capture
└── src/
    ├── main/java/com/samahith/scanner/
    │   ├── ScannerApplication.java
    │   ├── config/           # ScannerProperties (scanner.*)
    │   ├── target/           # TargetRegistry: the allow-list
    │   ├── http/             # UrlPolicy (SSRF guard), ScanHttpClient
    │   ├── check/            # header, crawler, DVWA auth, XSS, CSRF, JS libraries
    │   ├── scan/             # ScanService (async), ScanRun, ScanGuard (limits), ScanStore
    │   ├── report/           # ReportRenderer (Thymeleaf)
    │   ├── web/              # API controllers, SPA fallback, security headers
    │   │   └── dto/          # JSON records of the API
    │   └── demo/             # the vulnerable demo site and its loopback filter
    ├── main/resources/
    │   ├── application.yml
    │   ├── js-vulnerabilities.json
    │   ├── templates/        # report.html
    │   └── static/css/       # report styles (the dashboard is built into static/)
    └── test/java/...
```

## Screenshots

Captured by Playwright from the packaged app (`npm run screenshots`).

| | |
|---|---|
| **Dashboard** ![Dashboard](docs/screenshots/dashboard.png) | **Dashboard, light theme** ![Dashboard in the light theme](docs/screenshots/dashboard-light.png) |
| **New scan** ![New scan](docs/screenshots/new-scan.png) | **Live progress** ![Scan in progress](docs/screenshots/scan-progress.png) |
| **Scan result** ![Scan result](docs/screenshots/scan-detail.png) | **Finding** ![Finding detail](docs/screenshots/finding-detail.png) |
| **History** ![History](docs/screenshots/history.png) | **About** ![About](docs/screenshots/about.png) |

On a phone the sidebar becomes a top bar:

<img src="docs/screenshots/scan-detail-mobile.png" alt="Scan result on a phone" width="300">

Screenshots of the six phases of the original Python version (`phase*.png`) are in the
same folder.

## License

[MIT](LICENSE)
