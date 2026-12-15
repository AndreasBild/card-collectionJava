package de.maulmann.deploy;


import static org.junit.jupiter.api.Assertions.*;

import de.maulmann.pipeline.SiteBuilderPipeline;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("WebAssetUploader")
class WebAssetUploaderTest {

    @Test
    @DisplayName("maps every uploaded image type to its content type (callers pass lower-cased names)")
    void imageContentTypes() {
        assertEquals("image/avif", WebAssetUploader.determineImageContentType("a.avif"));
        assertEquals("image/webp", WebAssetUploader.determineImageContentType("a.webp"));
        assertEquals("image/png", WebAssetUploader.determineImageContentType("a.png"));
        assertEquals("image/jpeg", WebAssetUploader.determineImageContentType("a.jpg"));
        assertEquals("image/jpeg", WebAssetUploader.determineImageContentType("a.jpeg"));
        assertEquals("image/gif", WebAssetUploader.determineImageContentType("a.gif"));
        assertEquals("image/svg+xml", WebAssetUploader.determineImageContentType("a.svg"));
        assertEquals("image/x-icon", WebAssetUploader.determineImageContentType("a.ico"));
    }

    @Test
    @DisplayName("returns null for non-image files so they are never uploaded as images")
    void nonImagesAreRejected() {
        assertNull(WebAssetUploader.determineImageContentType("index.html"));
        assertNull(WebAssetUploader.determineImageContentType("notes.txt"));
        assertNull(WebAssetUploader.determineImageContentType("avif"));
        assertNull(WebAssetUploader.determineImageContentType(""));
    }

    @Test
    @DisplayName("cache policy: fingerprinted/static assets are immutable, HTML and the service worker always revalidate")
    void cachePolicyConstants() {
        assertTrue(WebAssetUploader.CACHE_LONG.contains("immutable"));
        assertTrue(WebAssetUploader.CACHE_LONG.contains("max-age=31536000"));
        assertTrue(WebAssetUploader.CACHE_SHORT.contains("must-revalidate"));
        assertEquals(WebAssetUploader.CACHE_SHORT, WebAssetUploader.resolveWebAsset("index.html").cacheControl());
        assertEquals(WebAssetUploader.CACHE_SHORT, WebAssetUploader.resolveWebAsset("serviceworker.js").cacheControl());
        assertEquals(WebAssetUploader.CACHE_LONG, WebAssetUploader.resolveWebAsset("main.css").cacheControl());
    }

    @Test
    @DisplayName("SiteBuilderPipeline keeps its delegates for the extracted upload rules")
    void pipelineDelegatesStillWork() {
        assertEquals(
                WebAssetUploader.resolveWebAsset("main.css"), SiteBuilderPipeline.resolveWebAsset("main.css"));
    }
}
