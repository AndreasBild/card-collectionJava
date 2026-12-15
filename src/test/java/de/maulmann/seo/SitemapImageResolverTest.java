package de.maulmann.seo;


import static org.junit.jupiter.api.Assertions.*;

import de.maulmann.core.CardUtils;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("SitemapImageResolver")
class SitemapImageResolverTest {

    private static final String BASE = CardUtils.BASE_URL;

    @Test
    @DisplayName("resolveImageLoc rejects empty, null and data: URIs")
    void rejectsUnusableSources() {
        assertEquals("", SitemapImageResolver.resolveImageLoc("cards/1994/x.html", null));
        assertEquals("", SitemapImageResolver.resolveImageLoc("cards/1994/x.html", ""));
        assertEquals("", SitemapImageResolver.resolveImageLoc("cards/1994/x.html", "data:image/png;base64,AAAA"));
    }

    @Test
    @DisplayName("resolveImageLoc keeps absolute and protocol-relative URLs")
    void keepsAbsoluteUrls() {
        assertEquals("https://cdn.example/a.avif", SitemapImageResolver.resolveImageLoc("x.html", "https://cdn.example/a.avif"));
        assertEquals("https://cdn.example/a.avif", SitemapImageResolver.resolveImageLoc("x.html", "//cdn.example/a.avif"));
    }

    @Test
    @DisplayName("resolveImageLoc resolves root-relative and page-relative paths")
    void resolvesRelativePaths() {
        assertEquals(BASE + "/images/a.avif", SitemapImageResolver.resolveImageLoc("cards/1994/x.html", "/images/a.avif"));
        assertEquals(BASE + "/images/1994/a.avif", SitemapImageResolver.resolveImageLoc("cards/1994/x.html", "../../images/1994/a.avif"));
        assertEquals(BASE + "/images/a.avif", SitemapImageResolver.resolveImageLoc("index.html", "images/a.avif"));
    }

    @Test
    @DisplayName("extractHighestResCandidate picks the largest width and density descriptor")
    void picksHighestRes() {
        assertEquals("c.avif", SitemapImageResolver.extractHighestResCandidate("a.avif 200w, b.avif 400w, c.avif 900w"));
        assertEquals("b.avif", SitemapImageResolver.extractHighestResCandidate("a.avif 1x, b.avif 2x"));
        assertEquals("", SitemapImageResolver.extractHighestResCandidate(null));
        assertEquals("", SitemapImageResolver.extractHighestResCandidate("   "));
    }

    @Test
    @DisplayName("extractHighestResCandidate prefers an undecorated URL over a -NNNw rendition when no descriptor is given")
    void prefersOriginalWithoutDescriptor() {
        assertEquals("card.avif", SitemapImageResolver.extractHighestResCandidate("card-200w.avif, card.avif"));
    }

    @Test
    @DisplayName("toHighResLoc strips the responsive width suffix and tolerates empty input")
    void stripsWidthSuffix() {
        assertEquals("", SitemapImageResolver.toHighResLoc(null));
        assertEquals("", SitemapImageResolver.toHighResLoc(""));
        assertEquals("https://cdn.example/a.avif", SitemapImageResolver.toHighResLoc("https://cdn.example/a-600w.avif"));
    }

    @Test
    @DisplayName("SitemapGenerator keeps its public delegate for extractHighestResCandidate")
    void generatorDelegateStillWorks() {
        assertEquals("b.avif", SitemapGenerator.extractHighestResCandidate("a.avif 100w, b.avif 200w"));
    }
}
