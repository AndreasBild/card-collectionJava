package de.maulmann.deploy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JSMinifierTest {

    @TempDir
    Path tempDir;

    @Test
    void stripsCommentsAndBlankLinesWhilePreservingAsi() {
        String js = """
                // leading comment
                const a = 1   /* inline block */

                const b = 2
                // trailing comment
                return a + b
                """;
        String min = JSMinifier.minifyJS(js);
        assertFalse(min.contains("leading comment"), min);
        assertFalse(min.contains("inline block"), min);
        assertFalse(min.contains("trailing comment"), min);
        assertTrue(min.contains("const a = 1 \nconst b = 2\nreturn a + b")
                || min.contains("const a = 1\nconst b = 2\nreturn a + b"), min);
    }

    @Test
    void preservesUrlsStringsRegexAndTemplateLiterals() {
        String js = """
                const url = "https://www.maulmann.de/cards/*not-comment*/";
                const re = /https?:\\/\\/[^/]+/gi;
                const tpl = `hello /* keep */ ${url} // keep`;
                """;
        String min = JSMinifier.minifyJS(js);
        assertTrue(min.contains("\"https://www.maulmann.de/cards/*not-comment*/\""), min);
        assertTrue(min.contains("/https?:\\/\\/[^/]+/gi"), min);
        assertTrue(min.contains("`hello /* keep */ ${url} // keep`"), min);
    }

    @Test
    void preservesNestedTemplateLiteralExpressions() {
        String js = "const s = `a ${fn({ k: `inner // keep` })} b`;";
        assertEquals(js, JSMinifier.minifyJS(js));
    }

    @Test
    void preservesRegexAfterKeywordsAndHandlesDivision() {
        String js = """
                function f(x) {
                    const y = x / 2; // division
                    return /abc\\/def/i.test(String(y));
                }
                """;
        String min = JSMinifier.minifyJS(js);
        assertFalse(min.contains("division"), min);
        assertTrue(min.contains("const y = x / 2;"), min);
        assertTrue(min.contains("return /abc\\/def/i.test(String(y));"), min);
    }

    @Test
    void minifiesFileToBytes() throws IOException {
        Path file = tempDir.resolve("sample.js");
        String js = "// comment\nconst x = 42;\n\n    console.log(x);\n";
        Files.writeString(file, js, StandardCharsets.UTF_8);

        byte[] out = JSMinifier.minifyJSToBytes(file.toFile());
        String result = new String(out, StandardCharsets.UTF_8);
        assertEquals("const x = 42;\nconsole.log(x);", result);
    }

    @Test
    void minifiesAllRealPwaScriptsWithSignificantSavings() throws IOException {
        List<String> scripts = List.of(
                "src/main/resources/pwa/card-detail.js",
                "src/main/resources/pwa/collection-overview.js",
                "src/main/resources/pwa/collector-features.js",
                "src/main/resources/pwa/serviceWorker.js"
        );
        for (String script : scripts) {
            Path path = Path.of(script);
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            String min = JSMinifier.minifyJS(raw);
            assertFalse(min.isBlank(), script + " must not minify to blank");
            double savings = 1.0 - ((double) min.length() / raw.length());
            assertTrue(savings > 0.15,
                    script + " expected >15% reduction, got " + String.format("%.1f%%", savings * 100));
        }
    }
}
