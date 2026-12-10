package com.samahith.scanner.target;

/** How the scanner logs in to a target before crawling. */
public enum AuthType {
    /** No login. */
    NONE,
    /** DVWA login form (username, password and the user_token CSRF field). */
    DVWA
}
