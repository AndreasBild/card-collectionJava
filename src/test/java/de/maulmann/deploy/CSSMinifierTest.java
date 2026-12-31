package de.maulmann.deploy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CSSMinifierTest {

    @TempDir
    Path tempDir;

    @Test
    void testMinifyCSSToBytes() throws IOException {
        Path sourceFile = tempDir.resolve("test.css");
        String cssContent = "body {\n  color: red;\n  font-size: 12px;\n}\n\na {\n  text-decoration: none;\n}";
        Files.write(sourceFile, cssContent.getBytes(StandardCharsets.UTF_8));

        byte[] minifiedBytes = CSSMinifier.minifyCSSToBytes(new File(sourceFile.toString()));
        String minifiedContent = new String(minifiedBytes, StandardCharsets.UTF_8);

        String expectedMinified = "body{color:red;font-size:12px}a{text-decoration:none}";
        assertEquals(expectedMinified, minifiedContent.replaceAll("\\s+", "").replaceAll(";}", "}"));
        assertTrue(minifiedContent.length() < cssContent.length());
    }

    @Test
    void preservesCalcOperatorSpacingAndMediaQueryParens() {
        String css = "@media screen and (max-width: 780px) { .box { width: calc(100% - 20px); height: calc(50% + 1rem); } }";
        String min = CSSMinifier.minifyCSS(css);
        assertTrue(min.contains("@media screen and (max-width:780px)"), min);
        assertTrue(min.contains("calc(100% - 20px)"), min);
        assertTrue(min.contains("calc(50% + 1rem)"), min);
    }

    @Test
    void preservesKeyframePercentagesAndQuotedStrings() {
        String css = "@keyframes fade { 0% { opacity: 0; } 100% { opacity: 1; } } .x::before { content: \"/* not a comment */  keep\"; }";
        String min = CSSMinifier.minifyCSS(css);
        assertTrue(min.contains("0%{opacity:0}"), min);
        assertTrue(min.contains("100%{opacity:1}"), min);
        assertTrue(min.contains("content:\"/* not a comment */  keep\""), min);
    }

    @Test
    void shortensHexLeadingZerosAndZeroUnits() {
        String css = ".a { color: #ffffff; margin: 0px 0em 0.5rem; background: #112233; }";
        String min = CSSMinifier.minifyCSS(css);
        assertEquals(".a{color:#fff;margin:0 0 .5rem;background:#123}", min);
    }

    @Test
    void preservesDescendantPseudoClassSelector() {
        String css = ".parent :first-child { color: red; }";
        String min = CSSMinifier.minifyCSS(css);
        assertEquals(".parent :first-child{color:red}", min);
    }

    @Test
    void minifiesRealMainStylesheetWithBalancedBraces() throws IOException {
        Path mainCss = Path.of("src/main/resources/css/main.css");
        String raw = Files.readString(mainCss, StandardCharsets.UTF_8);
        String min = CSSMinifier.minifyCSS(raw);

        assertTrue(min.length() < raw.length() * 0.8, "Expected significant CSS minification");
        long open = min.chars().filter(ch -> ch == '{').count();
        long close = min.chars().filter(ch -> ch == '}').count();
        assertEquals(open, close, "Minified main.css must have balanced braces");
    }
}
