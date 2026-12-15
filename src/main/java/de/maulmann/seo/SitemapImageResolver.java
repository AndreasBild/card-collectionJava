package de.maulmann.seo;


import de.maulmann.core.CardUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Pattern;

/**
 * Resolves {@code <img>} / {@code srcset} references found in generated pages to the absolute, highest
 * resolution image URL that is advertised in the image sitemaps.
 *
 * <p>Extracted from {@link SitemapGenerator} as a stateless unit so the URL rules can be tested in isolation.
 */
final class SitemapImageResolver {

    private static final String BASE_URL = CardUtils.BASE_URL;
    private static final String OUTPUT_DIR = "output";

    private static final Pattern PATTERN_HIGH_RES = Pattern.compile("-\\d+w(\\.[a-zA-Z0-9]+)$");
    private static final Pattern PATTERN_RESPONSIVE_SUFFIX = Pattern.compile(".*-\\d+w\\.[a-zA-Z0-9]+$");

    private SitemapImageResolver() {}

    /** Resolves an {@code src} found on {@code pageRelativePath} to an absolute URL ({@code ""} if unusable). */
    static String resolveImageLoc(String pageRelativePath, String imgSrc) {
        if (imgSrc == null || imgSrc.isEmpty() || imgSrc.startsWith("data:")) return "";
        if (imgSrc.startsWith("http")) return imgSrc;
        if (imgSrc.startsWith("//")) return "https:" + imgSrc;

        String baseUrlStripped = BASE_URL;

        if (imgSrc.startsWith("/")) {
            return baseUrlStripped + imgSrc;
        }

        try {
            Path pagePath = Paths.get(pageRelativePath);
            Path parent = pagePath.getParent();

            String resultPath;
            if (parent == null) {
                resultPath = imgSrc;
            } else {
                resultPath = parent.resolve(imgSrc).normalize().toString().replace("\\", "/");
            }

            while (resultPath.startsWith("/")) resultPath = resultPath.substring(1);
            while (resultPath.startsWith("./")) resultPath = resultPath.substring(2);

            return baseUrlStripped + "/" + resultPath;
        } catch (Exception _) {
            return baseUrlStripped + "/" + imgSrc;
        }
    }

    /** Picks the candidate with the highest width/density descriptor from a {@code srcset} value. */
    static String extractHighestResCandidate(String srcset) {
        if (srcset == null || srcset.isBlank()) return "";
        String[] candidates = srcset.split(",");
        String bestUrl = "";
        double maxScore = -1.0;

        for (String candidate : candidates) {
            String trimmed = candidate.trim();
            if (trimmed.isEmpty()) continue;
            String[] parts = trimmed.split("\\s+");
            String url = parts[0];
            double score = 0.0;

            if (parts.length > 1) {
                String descriptor = parts[1].toLowerCase();
                if (descriptor.endsWith("w")) {
                    try {
                        score = Double.parseDouble(descriptor.substring(0, descriptor.length() - 1));
                    } catch (NumberFormatException ignored) {
                    }
                } else if (descriptor.endsWith("x")) {
                    try {
                        score = Double.parseDouble(descriptor.substring(0, descriptor.length() - 1)) * 1000.0;
                    } catch (NumberFormatException ignored) {
                    }
                }
            } else {
                if (!PATTERN_RESPONSIVE_SUFFIX.matcher(url).matches()) {
                    score = 1000.0;
                } else {
                    score = 1.0;
                }
            }

            if (score > maxScore) {
                maxScore = score;
                bestUrl = url;
            }
        }
        return bestUrl;
    }

    /** Strips a responsive {@code -NNNw} suffix and prefers an on-disk file that actually exists. */
    static String toHighResLoc(String absImageLoc) {
        if (absImageLoc == null || absImageLoc.isEmpty()) return "";
        String highRes = PATTERN_HIGH_RES.matcher(absImageLoc).replaceAll("$1");

        if (highRes.startsWith(BASE_URL + "/")) {
            String relPath = highRes.substring((BASE_URL + "/").length());
            if (Files.exists(Paths.get(OUTPUT_DIR, relPath))) {
                return highRes;
            }
            if (relPath.endsWith(".avif")) {
                String jpgRel = relPath.substring(0, relPath.length() - 5) + ".jpg";
                if (Files.exists(Paths.get(OUTPUT_DIR, jpgRel))) {
                    return BASE_URL + "/" + jpgRel;
                }
                String pngRel = relPath.substring(0, relPath.length() - 5) + ".png";
                if (Files.exists(Paths.get(OUTPUT_DIR, pngRel))) {
                    return BASE_URL + "/" + pngRel;
                }
            }
        }
        return highRes;
    }
}
