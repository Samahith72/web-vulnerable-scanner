# OWASP Top 10 Mapping

This document tracks which scanner features map to which OWASP Top 10 (2021) category.

| Feature | Class | OWASP Category | Status |
|---|---|---|---|
| Security Header Checker | `HeaderChecker` | A05:2021 – Security Misconfiguration | ✅ Complete |
| Crawler | `Crawler` | N/A (supporting component) | ✅ Complete |
| DVWA Login | `DvwaAuthenticator` | N/A (supporting component) | ✅ Complete |
| Reflected XSS Check | `XssChecker` | A03:2021 – Injection | ✅ Complete |
| CSRF Token Check | `CsrfChecker` | A01:2021 – Broken Access Control | ✅ Complete |
| Outdated / End-of-life JS Library Check | `JsLibraryChecker` | A06:2021 – Vulnerable and Outdated Components | ✅ Complete |
| HTML Report and JSON API | `ReportRenderer`, `ScanApiController` | N/A (output component) | ✅ Complete |

Every finding carries its category in the `owasp` field of the JSON report and in the
HTML report.

## How the scanner protects itself

The scanner runs on the public internet, so it applies the same Top 10 categories to
its own code:

| OWASP Category | Control in the scanner |
|---|---|
| A01:2021 – Broken Access Control | Only allow-listed targets can be scanned. The demo site is served to loopback clients only. The UI form refuses cross-origin posts. |
| A03:2021 – Injection | Reports are rendered with auto-escaping Thymeleaf templates, and a strict Content-Security-Policy is sent. |
| A05:2021 – Security Misconfiguration | CSP, `X-Frame-Options`, `X-Content-Type-Options` and `Referrer-Policy` on every page. Only the health endpoint is exposed, without details. Error pages show no stack traces or messages. The container runs as a non-root user. |
| A06:2021 – Vulnerable and Outdated Components | Dependabot proposes weekly updates for Maven, GitHub Actions and Docker base images. |
| A10:2021 – Server-Side Request Forgery | `UrlPolicy` checks every request, redirect hop and crawled link: same origin and path prefix only, and no private, loopback, link-local or metadata addresses. Automatic redirects are off. |
