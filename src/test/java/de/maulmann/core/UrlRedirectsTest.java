package de.maulmann.core;


import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("UrlRedirects Tests")
class UrlRedirectsTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("load returns empty map when config file does not exist")
    void loadMissingFileReturnsEmpty() {
        assertTrue(UrlRedirects.load(tempDir.resolve("missing.json")).isEmpty());
    }

    @Test
    @DisplayName("load normalizes leading slashes and preserves insertion order")
    void loadNormalizesPaths() throws Exception {
        Path config = tempDir.resolve("url-redirects.json");
        Files.writeString(config, """
                {
                  "/cards/2004-05/old.html": "/cards/2004-05/new.html",
                  "cards\\\\2004-05\\\\old2.html": "cards/2004-05/new2.html"
                }
                """);

        Map<String, String> redirects = UrlRedirects.load(config);
        assertEquals(2, redirects.size());
        assertEquals("cards/2004-05/new.html", redirects.get("cards/2004-05/old.html"));
        assertEquals("cards/2004-05/new2.html", redirects.get("cards/2004-05/old2.html"));
    }

    @Test
    @DisplayName("normalizeRelativePath and toWebsiteRedirectLocation handle slashes consistently")
    void normalizeAndRedirectLocation() {
        assertEquals("cards/2004-05/card.html", UrlRedirects.normalizeRelativePath("///cards\\2004-05/card.html"));
        assertEquals("", UrlRedirects.normalizeRelativePath(null));
        assertEquals("/cards/2004-05/card.html", UrlRedirects.toWebsiteRedirectLocation("cards/2004-05/card.html"));
        assertEquals("/cards/2004-05/card.html", UrlRedirects.toWebsiteRedirectLocation("/cards/2004-05/card.html"));
    }

    @Test
    @DisplayName("buildRedirectHtml emits noindex,follow, canonical link, and meta refresh")
    void buildRedirectHtmlContainsRequiredTags() {
        String html = UrlRedirects.buildRedirectHtml("/cards/2004-05/new.html");
        assertTrue(html.contains("<meta name=\"robots\" content=\"noindex, follow\">"));
        assertTrue(html.contains("<link rel=\"canonical\" href=\"https://www.maulmann.de/cards/2004-05/new.html\">"));
        assertTrue(html.contains("<meta http-equiv=\"refresh\" content=\"0; url=/cards/2004-05/new.html\">"));
        assertTrue(html.contains("<a href=\"/cards/2004-05/new.html\">https://www.maulmann.de/cards/2004-05/new.html</a>"));
    }

    @Test
    @DisplayName("writeStaticRedirects creates stubs and skips unchanged rewrites")
    void writeStaticRedirectsCreatesFiles() throws Exception {
        Map<String, String> redirects = Map.of(
                "cards/2004-05/old.html", "cards/2004-05/new.html");

        int firstCount = UrlRedirects.writeStaticRedirects(tempDir, redirects);
        assertEquals(1, firstCount);

        Path stub = tempDir.resolve("cards/2004-05/old.html");
        assertTrue(Files.exists(stub));
        String content = Files.readString(stub);
        assertTrue(content.contains("url=/cards/2004-05/new.html"));

        int secondCount = UrlRedirects.writeStaticRedirects(tempDir, redirects);
        assertEquals(1, secondCount);
    }

    @Test
    @DisplayName("writeStaticRedirects rejects path traversal outside output directory")
    void writeStaticRedirectsRejectsTraversal() {
        Map<String, String> redirects = Map.of("../escape.html", "cards/2004-05/new.html");
        assertThrows(IllegalArgumentException.class,
                () -> UrlRedirects.writeStaticRedirects(tempDir, redirects));
    }
}
