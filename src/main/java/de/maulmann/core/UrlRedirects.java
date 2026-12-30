package de.maulmann.core;


import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Registry and static HTML generator for permanent (301) redirects from retired card URLs to their
 * canonical replacement URLs.
 *
 * <p>Loaded from {@code content/json/url-redirects.json}. Lives in {@code de.maulmann.core} with no
 * cross-package dependencies so the package DAG remains strictly acyclic.
 */
public final class UrlRedirects {

    private static final Logger log = LoggerFactory.getLogger(UrlRedirects.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<LinkedHashMap<String, String>> MAP_TYPE =
            new TypeReference<>() {};

    public static final Path DEFAULT_CONFIG = Paths.get("content/json/url-redirects.json");

    private UrlRedirects() {}

    /** Loads the default redirect registry ({@code content/json/url-redirects.json}). */
    public static Map<String, String> load() {
        return load(DEFAULT_CONFIG);
    }

    /**
     * Loads a redirect registry JSON file mapping old relative paths to target relative paths.
     * Leading slashes are normalized away. Returns an empty map if the file does not exist.
     */
    public static Map<String, String> load(Path configPath) {
        if (configPath == null || !Files.exists(configPath)) {
            return Map.of();
        }
        try {
            LinkedHashMap<String, String> raw = MAPPER.readValue(configPath.toFile(), MAP_TYPE);
            if (raw == null || raw.isEmpty()) {
                return Map.of();
            }
            LinkedHashMap<String, String> normalized = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : raw.entrySet()) {
                String source = normalizeRelativePath(entry.getKey());
                String target = normalizeRelativePath(entry.getValue());
                if (!source.isEmpty() && !target.isEmpty()) {
                    normalized.put(source, target);
                }
            }
            return Collections.unmodifiableMap(normalized);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read URL redirects from " + configPath, e);
        }
    }

    /** Replaces backslashes with forward slashes and strips any leading slashes. */
    public static String normalizeRelativePath(String path) {
        if (path == null) {
            return "";
        }
        String normalized = path.trim().replace('\\', '/');
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        return normalized;
    }

    /** Returns the S3 {@code x-amz-website-redirect-location} header value (leading slash). */
    public static String toWebsiteRedirectLocation(String targetRelativePath) {
        return "/" + normalizeRelativePath(targetRelativePath);
    }

    /**
     * Builds a minimal HTML5 redirect stub for local previews, REST origins, and crawlers that
     * follow canonical / meta-refresh signals.
     */
    public static String buildRedirectHtml(String targetRelativePath) {
        String normalizedTarget = normalizeRelativePath(targetRelativePath);
        String relativeHref = "/" + normalizedTarget;
        String canonicalUrl = CardUtils.BASE_URL + "/" + normalizedTarget;
        String escapedHref = CardUtils.escapeHtml(relativeHref);
        String escapedCanonical = CardUtils.escapeHtml(canonicalUrl);
        return "<!DOCTYPE html>\n"
                + "<html lang=\"en\">\n"
                + "<head>\n"
                + "  <meta charset=\"utf-8\">\n"
                + "  <meta name=\"robots\" content=\"noindex, follow\">\n"
                + "  <link rel=\"canonical\" href=\"" + escapedCanonical + "\">\n"
                + "  <meta http-equiv=\"refresh\" content=\"0; url=" + escapedHref + "\">\n"
                + "  <title>Moved Permanently</title>\n"
                + "</head>\n"
                + "<body>\n"
                + "  <p>This page has moved permanently to <a href=\"" + escapedHref + "\">"
                + escapedCanonical + "</a>.</p>\n"
                + "</body>\n"
                + "</html>\n";
    }

    /** Writes static redirect stub files into {@code outputDir} from {@link #DEFAULT_CONFIG}. */
    public static int writeStaticRedirects(Path outputDir) {
        return writeStaticRedirects(outputDir, load());
    }

    /**
     * Writes static redirect stub HTML files into {@code outputDir} for every entry in {@code redirects}.
     * Files are only rewritten when missing or changed. Returns the number of entries processed.
     */
    public static int writeStaticRedirects(Path outputDir, Map<String, String> redirects) {
        if (outputDir == null || redirects == null || redirects.isEmpty()) {
            return 0;
        }
        Path normalizedRoot = outputDir.toAbsolutePath().normalize();
        int count = 0;
        for (Map.Entry<String, String> entry : redirects.entrySet()) {
            String source = normalizeRelativePath(entry.getKey());
            String target = normalizeRelativePath(entry.getValue());
            if (source.isEmpty() || target.isEmpty()) {
                continue;
            }
            Path destination = normalizedRoot.resolve(source).normalize();
            if (!destination.startsWith(normalizedRoot)) {
                throw new IllegalArgumentException(
                        "Redirect source path escapes output directory: " + entry.getKey());
            }
            String html = buildRedirectHtml(target);
            try {
                if (Files.exists(destination)
                        && html.equals(Files.readString(destination, StandardCharsets.UTF_8))) {
                    count++;
                    continue;
                }
                if (destination.getParent() != null) {
                    Files.createDirectories(destination.getParent());
                }
                Files.writeString(destination, html, StandardCharsets.UTF_8);
                count++;
            } catch (IOException e) {
                throw new IllegalStateException("Failed to write static redirect " + destination, e);
            }
        }
        log.info("Ensured {} static redirect stub(s) in {}.", count, outputDir);
        return count;
    }
}
