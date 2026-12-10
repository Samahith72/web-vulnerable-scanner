package com.samahith.scanner.check;

import java.net.URI;
import java.util.List;
import java.util.Optional;

/**
 * A form found by the crawler.
 *
 * @param page   URL of the page the form is on
 * @param action the action attribute as written in the page ("" when missing)
 * @param method lower-case method, "get" or "post"
 * @param fields the form's inputs
 */
public record HtmlForm(String page, String action, String method, List<FormField> fields) {

    public HtmlForm {
        fields = List.copyOf(fields);
    }

    /**
     * Where the form submits to: the action resolved against the page it was found on
     * (not against the site root), or the page itself when there is no action.
     */
    public Optional<URI> actionUri() {
        try {
            URI pageUri = URI.create(page);
            if (action == null || action.isBlank()) {
                return Optional.of(pageUri);
            }
            return Optional.of(pageUri.resolve(action.trim()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public boolean isPost() {
        return "post".equalsIgnoreCase(method);
    }
}
