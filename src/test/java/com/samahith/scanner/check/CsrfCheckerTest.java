package com.samahith.scanner.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Port of tests/test_csrf_check.py. */
class CsrfCheckerTest {

    @Nested
    class HasCsrfToken {

        @Test
        void detectsStandardCsrfField() {
            assertThat(CsrfChecker.hasCsrfToken(List.of(
                    new FormField("username", "text"),
                    new FormField("csrf_token", "hidden")))).isTrue();
        }

        @Test
        void detectsUserTokenField() {
            // DVWA uses 'user_token' as its CSRF field name.
            assertThat(CsrfChecker.hasCsrfToken(List.of(new FormField("user_token", "hidden")))).isTrue();
        }

        @Test
        void detectsHiddenFieldWithTokenInName() {
            assertThat(CsrfChecker.hasCsrfToken(List.of(new FormField("my_token_value", "hidden")))).isTrue();
        }

        @Test
        void noCsrfTokenReturnsFalse() {
            assertThat(CsrfChecker.hasCsrfToken(List.of(
                    new FormField("username", "text"),
                    new FormField("password", "password")))).isFalse();
        }

        @Test
        void emptyFieldsReturnsFalse() {
            assertThat(CsrfChecker.hasCsrfToken(List.of())).isFalse();
        }
    }

    @Nested
    class CheckCsrf {

        private final CsrfChecker checker = new CsrfChecker();

        private HtmlForm form(String method, List<FormField> fields) {
            return new HtmlForm("http://test.com/form-page", "/submit", method, fields);
        }

        @Test
        void postFormWithoutCsrfFlagged() {
            List<Finding> findings = checker.check(List.of(form("post", List.of(
                    new FormField("username", "text"),
                    new FormField("password", "password")))));

            assertThat(findings).hasSize(1);
            assertThat(findings.get(0).check()).isEqualTo("Missing CSRF Token");
            assertThat(findings.get(0).severity()).isEqualTo(Severity.HIGH);
            assertThat(findings.get(0).url()).isEqualTo("http://test.com/submit");
        }

        @Test
        void postFormWithCsrfNotFlagged() {
            assertThat(checker.check(List.of(form("post", List.of(
                    new FormField("username", "text"),
                    new FormField("csrf_token", "hidden")))))).isEmpty();
        }

        @Test
        void getFormNotChecked() {
            // GET forms are never flagged for missing CSRF.
            assertThat(checker.check(List.of(form("get", List.of(new FormField("search", "text")))))).isEmpty();
        }

        @Test
        void emptyFormsList() {
            assertThat(checker.check(List.of())).isEmpty();
        }

        @Test
        void multipleFormsFlagsCorrectOnes() {
            List<Finding> findings = checker.check(List.of(
                    form("post", List.of(new FormField("email", "text"))),
                    form("post", List.of(new FormField("csrf_token", "hidden"))),
                    form("get", List.of(new FormField("q", "text")))));

            assertThat(findings).hasSize(1);
        }
    }
}
