package com.samahith.scanner.scan;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DisplayUrlTest {

    private static final String DEMO = "http://127.0.0.1:8080/demo/";

    @Test
    void demoUrlsAreShownRelativeToTheTarget() {
        assertThat(DisplayUrl.of("http://127.0.0.1:8080/demo/search", DEMO, true)).isEqualTo("/demo/search");
        assertThat(DisplayUrl.of("http://127.0.0.1:8080/demo/", DEMO, true)).isEqualTo("/demo/");
        assertThat(DisplayUrl.of("http://127.0.0.1:8080", DEMO, true)).isEqualTo("/");
    }

    @Test
    void queriesAndPayloadsAreKeptAsTheyAre() {
        String url = "http://127.0.0.1:8080/demo/search?q=<script>xss_1</script>#top";

        assertThat(DisplayUrl.of(url, DEMO, true)).isEqualTo("/demo/search?q=<script>xss_1</script>#top");
    }

    @Test
    void otherTargetsKeepTheFullUrl() {
        assertThat(DisplayUrl.of("https://lab.example.com/app/login", "https://lab.example.com/app/", false))
                .isEqualTo("https://lab.example.com/app/login");
    }

    @Test
    void onlyTheTargetsExactOriginIsRemoved() {
        // A longer port that merely starts with the target's, and another host, stay absolute.
        assertThat(DisplayUrl.of("http://127.0.0.1:80809/demo/", DEMO, true)).isEqualTo("http://127.0.0.1:80809/demo/");
        assertThat(DisplayUrl.of("http://example.com/demo/", DEMO, true)).isEqualTo("http://example.com/demo/");
    }

    @Test
    void missingValuesPassThrough() {
        assertThat(DisplayUrl.of(null, DEMO, true)).isNull();
        assertThat(DisplayUrl.of("http://127.0.0.1:8080/demo/", null, true)).isEqualTo("http://127.0.0.1:8080/demo/");
    }
}
