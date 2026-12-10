package com.samahith.scanner.demo;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.util.HtmlUtils;

/**
 * A small, DELIBERATELY VULNERABLE site that is the default scan target:
 * <ul>
 *   <li>/demo/search reflects the {@code q} parameter without escaping (reflected XSS);</li>
 *   <li>/demo/contact has a POST form without a CSRF token;</li>
 *   <li>every page loads a script named jquery-1.12.4.min.js (an outdated version);</li>
 *   <li>no security headers are sent.</li>
 * </ul>
 * {@link DemoLoopbackFilter} serves it only to loopback clients, so it is never reachable
 * from the internet, only by the scanner running in the same process.
 */
@Controller
@ResponseBody
public class DemoController {

    private static final String HTML = MediaType.TEXT_HTML_VALUE + ";charset=UTF-8";

    private static String page(String title, String body) {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8">
                  <title>%s - Demo Shop</title>
                  <script src="/demo/js/jquery-1.12.4.min.js"></script>
                </head>
                <body>
                  <nav>
                    <a href="/demo/">Home</a>
                    <a href="search">Search</a>
                    <a href="contact">Contact</a>
                    <a href="about">About</a>
                    <a href="logout">Log out</a>
                    <a href="/">Scanner home (outside the demo)</a>
                    <a href="https://example.com/">External link</a>
                  </nav>
                  <h1>%s</h1>
                  %s
                </body>
                </html>
                """.formatted(title, title, body);
    }

    @GetMapping(path = {"/demo", "/demo/"}, produces = HTML)
    public String index() {
        return page("Demo Shop", """
                <p>A deliberately vulnerable site for the scanner to find issues in.</p>
                <form action="search" method="get">
                  <input type="text" name="q" placeholder="Search products">
                  <input type="submit" value="Search">
                </form>
                """);
    }

    /** VULNERABLE: reflects {@code q} unescaped. */
    @GetMapping(path = "/demo/search", produces = HTML)
    public String search(@RequestParam(name = "q", defaultValue = "") String q) {
        String results = q.isEmpty() ? "" : "<p>Results for: " + q + "</p><p>No products found.</p>";
        return page("Search", """
                <form action="search" method="get">
                  <input type="text" name="q">
                  <input type="submit" value="Search">
                </form>
                """ + results);
    }

    /** VULNERABLE: a state-changing POST form without a CSRF token. */
    @GetMapping(path = "/demo/contact", produces = HTML)
    public String contact() {
        return page("Contact", """
                <form action="contact" method="post">
                  <input type="text" name="name">
                  <textarea name="message"></textarea>
                  <input type="submit" value="Send">
                </form>
                """);
    }

    /** The POST response escapes its input, so the XSS check must not flag it. */
    @PostMapping(path = "/demo/contact", produces = HTML)
    public String contactSubmit(@RequestParam(name = "name", defaultValue = "") String name) {
        return page("Contact", "<p>Thanks, " + HtmlUtils.htmlEscape(name) + ". We will be in touch.</p>");
    }

    @GetMapping(path = "/demo/about", produces = HTML)
    public String about() {
        return page("About", "<p>Demo Shop sells nothing. It exists to be scanned.</p>");
    }

    /** The crawler must skip this link; requesting it would end a real session. */
    @GetMapping(path = "/demo/logout", produces = HTML)
    public String logout() {
        return page("Logged out", "<p>You have been logged out.</p>");
    }

    /** Not jQuery: a stub whose file name advertises an outdated version. */
    @GetMapping(path = "/demo/js/jquery-1.12.4.min.js", produces = "application/javascript")
    public ResponseEntity<String> jquery() {
        return ResponseEntity.ok("/* Demo stub named like jQuery 1.12.4. Not the real library. */\n");
    }
}
