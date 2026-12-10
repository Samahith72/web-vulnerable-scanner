package com.samahith.scanner.check;

/**
 * An input of an HTML form.
 *
 * @param name  the field name, or null when it has none
 * @param type  lower-case input type ("text", "hidden", ...; "textarea" and "select" for those tags)
 * @param value the default value from the page, or ""
 */
public record FormField(String name, String type, String value) {

    public FormField(String name, String type) {
        this(name, type, "");
    }
}
