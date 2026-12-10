package com.samahith.scanner.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the React app's index.html for client-side routes such as /scans/123, so a reload
 * or a shared link works. Paths under /api, /actuator, /demo and /error, and anything with a
 * file extension (built assets), are never caught here.
 */
@Controller
public class SpaController {

    private static final String ROUTE = "{path:^(?!api$|actuator$|demo$|error$|assets$)[^.]*$}";

    @GetMapping({"/", "/" + ROUTE, "/" + ROUTE + "/**"})
    public String index() {
        return "forward:/index.html";
    }
}
