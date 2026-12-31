package de.maulmann.deploy;


import de.maulmann.core.FileTracker;
import java.nio.file.Files;
import java.nio.file.Path;
import software.amazon.awssdk.services.s3.S3AsyncClient;

/**
 * Upload rules for generated web assets (content type, cache policy, minification, Brotli) and the
 * image content-type mapping.
 *
 * <p>Extracted from {@code SiteBuilderPipeline}; the rules are moved verbatim because they decide the cache
 * headers every visitor receives.
 */
public final class WebAssetUploader {

    /** How a web asset is prepared before upload. */
    public enum AssetTransform {
        MINIFY_HTML,
        MINIFY_CSS,
        MINIFY_JS,
        NONE
    }

    /**
     * Upload rules for one web asset type.
     * {@code brotli} assets are (optionally minified and) Brotli-compressed; the others are uploaded as-is.
     */
    public record WebAssetSpec(String contentType, String cacheControl, AssetTransform transform, boolean brotli) {}

    // --- CACHE CONTROL CONSTANTS ---
    public static final String CACHE_LONG = "public, max-age=31536000, immutable";
    public static final String CACHE_SHORT = "max-age=0, must-revalidate";

    private WebAssetUploader() {}

    /** Quality used for Brotli compression during uploads (speed/size trade-off for CI runs). */
    private static final int BROTLI_UPLOAD_QUALITY = 9;

    /** Returns the upload rules for a (lower-cased) file name, or null if the type is not uploaded. */
    public static WebAssetSpec resolveWebAsset(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String ext = dot >= 0 ? fileName.substring(dot + 1) : "";
        return switch (ext) {
            case "html" -> new WebAssetSpec("text/html; charset=utf-8", CACHE_SHORT, AssetTransform.MINIFY_HTML, true);
            case "css" -> new WebAssetSpec("text/css; charset=utf-8", CACHE_LONG, AssetTransform.MINIFY_CSS, true);
            case "js" -> new WebAssetSpec("application/javascript; charset=utf-8",
                    fileName.equals("serviceworker.js") ? CACHE_SHORT : CACHE_LONG, AssetTransform.MINIFY_JS, true);
            case "json" -> new WebAssetSpec("application/json; charset=utf-8", CACHE_SHORT, AssetTransform.NONE, true);
            case "xml" -> new WebAssetSpec("application/xml; charset=utf-8", CACHE_SHORT, AssetTransform.NONE, false);
            case "xsl" -> new WebAssetSpec("application/xml; charset=utf-8", CACHE_SHORT, AssetTransform.NONE, true);
            case "ico" -> new WebAssetSpec("image/x-icon", CACHE_LONG, AssetTransform.NONE, false);
            case "txt" -> new WebAssetSpec("text/plain; charset=utf-8", CACHE_SHORT, AssetTransform.NONE, false);
            default -> null;
        };
    }

    /** Prepares (minify + Brotli, or raw) and uploads one web asset, recording byte metrics. */
    public static void uploadWebAsset(S3AsyncClient s3Client, Path file, String s3Key, WebAssetSpec spec,
                                      DeploymentMetrics metrics, FileTracker tracker, String currentHash) throws Exception {
        uploadWebAsset(s3Client, file, s3Key, spec, metrics, tracker, currentHash, null);
    }

    /** Prepares (minify + Brotli, or raw) and uploads one web asset with an optional S3 redirect target. */
    public static void uploadWebAsset(S3AsyncClient s3Client, Path file, String s3Key, WebAssetSpec spec,
                                      DeploymentMetrics metrics, FileTracker tracker, String currentHash,
                                      String websiteRedirectLocation) throws Exception {
        if (!spec.brotli()) {
            long size = Files.size(file);
            metrics.rawWebBytes.addAndGet(size);
            metrics.compressedWebBytes.addAndGet(size);
            S3Uploader.uploadRawFile(s3Client, file, s3Key, spec.contentType(), spec.cacheControl(),
                    metrics.webFilesUploaded, tracker, currentHash);
            return;
        }

        byte[] raw = switch (spec.transform()) {
            case MINIFY_HTML -> HTMLMinifier.minifyHTMLToBytes(file.toFile());
            case MINIFY_CSS -> CSSMinifier.minifyCSSToBytes(file.toFile());
            case MINIFY_JS -> JSMinifier.minifyJSToBytes(file.toFile());
            case NONE -> Files.readAllBytes(file);
        };
        metrics.rawWebBytes.addAndGet(raw.length);
        byte[] brData = BrotliCompressor.compressBytes(raw, BROTLI_UPLOAD_QUALITY);
        metrics.compressedWebBytes.addAndGet(brData.length);
        S3Uploader.uploadBytes(s3Client, s3Key, brData, spec.contentType(), "br", spec.cacheControl(),
                websiteRedirectLocation, metrics.webFilesUploaded, tracker, file, currentHash);
    }

    public static String determineImageContentType(String fileName) {
        if (fileName.endsWith(".avif")) return "image/avif";
        if (fileName.endsWith(".webp")) return "image/webp";
        if (fileName.endsWith(".png")) return "image/png";
        if (fileName.endsWith(".jpg") || fileName.endsWith(".jpeg")) return "image/jpeg";
        if (fileName.endsWith(".gif")) return "image/gif";
        if (fileName.endsWith(".svg")) return "image/svg+xml";
        if (fileName.endsWith(".ico")) return "image/x-icon";
        return null;
    }
}
