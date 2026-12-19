package de.maulmann.media;


import de.maulmann.model.CardData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Resolves which scan image on disk belongs to a card and whether it is landscape.
 *
 * <p>Extracted from {@code CardPageGenerator}. The disk is indexed once (lazily, double-checked locking) and
 * all lookups are served from in-memory caches, because this is queried for every card during page
 * generation. {@link #refreshExistingImageKeys()} drops all caches; {@link #resetExistingImageKeys()} drops
 * only the disk index (the behaviour {@code CardPageGenerator.run} always had).
 */
public final class CardImageResolver {

    private static final Logger log = LoggerFactory.getLogger(CardImageResolver.class);

    private static final Map<String, String> DISK_IMAGE_CACHE = new ConcurrentHashMap<>();

    static final Pattern PATTERN_ALT_BASE = Pattern.compile("-sn(-?\\d+)-\\d+");
    static final Pattern PATTERN_ALT_BASE_NO_ZERO = Pattern.compile("-sn(-?)0(\\d+)");
    static final Pattern PATTERN_ALT_BASE_NEG = Pattern.compile("-sn-(\\d+)");
    static final Pattern PATTERN_ALT_VAR1 = Pattern.compile("-[^-]+-(\\d+|[A-Z0-9]+)$");
    static final Pattern PATTERN_ALT_VAR2 = Pattern.compile("-[^-]+-[^-]+-(\\d+|[A-Z0-9]+)$");

    private CardImageResolver() {}

    /** Drops only the disk index so the next lookup re-scans {@code images/} and {@code output/images/}. */
    public static void resetExistingImageKeys() {
        EXISTING_IMAGE_KEYS = null;
    }

    private static volatile Set<String> EXISTING_IMAGE_KEYS = null;

    public static void refreshExistingImageKeys() {
        synchronized (CardImageResolver.class) {
            EXISTING_IMAGE_KEYS = null;
            DISK_IMAGE_CACHE.clear();
            ORIENTATION_CACHE.clear();
        }
    }

    public static Set<String> getExistingImageKeys() {
        if (EXISTING_IMAGE_KEYS == null) {
            synchronized (CardImageResolver.class) {
                if (EXISTING_IMAGE_KEYS == null) {
                    Set<String> keys = new HashSet<>();
                    indexImageDir(Paths.get("images"), keys);
                    indexImageDir(Paths.get("output", "images"), keys);
                    EXISTING_IMAGE_KEYS = Collections.unmodifiableSet(keys);
                }
            }
        }
        return EXISTING_IMAGE_KEYS;
    }

    private static void indexImageDir(Path dir, Set<String> keys) {
        if (Files.exists(dir)) {
            try (Stream<Path> stream = Files.walk(dir)) {
                stream.filter(Files::isRegularFile).forEach(p -> {
                    String rel = dir.relativize(p).toString().replace('\\', '/');
                    keys.add(rel.toLowerCase());
                });
            } catch (IOException e) {
                log.warn("Could not index images in {}: {}", dir, e.getMessage());
            }
        }
    }

    public static String resolveDiskImageBase(String seasonFolder, String imageBaseName, CardData c) {
        String cacheKey = seasonFolder + ":" + imageBaseName;
        return DISK_IMAGE_CACHE.computeIfAbsent(cacheKey, k -> resolveDiskImageBaseInternal(seasonFolder, imageBaseName, c));
    }

    private static String resolveDiskImageBaseInternal(String seasonFolder, String imageBaseName, CardData c) {
        if (checkExists(seasonFolder, imageBaseName)) return imageBaseName;

        if (imageBaseName.contains("-sn")) {
            String altBase = PATTERN_ALT_BASE.matcher(imageBaseName).replaceAll("-sn$1");
            if (checkExists(seasonFolder, altBase)) return altBase;

            String altBaseNoZero = PATTERN_ALT_BASE_NO_ZERO.matcher(altBase).replaceAll("-sn$1$2");
            if (checkExists(seasonFolder, altBaseNoZero)) return altBaseNoZero;

            String altBaseNegative = PATTERN_ALT_BASE_NEG.matcher(imageBaseName).replaceAll("-sn$1");
            if (checkExists(seasonFolder, altBaseNegative)) return altBaseNegative;
        }

        String altVariant1 = PATTERN_ALT_VAR1.matcher(imageBaseName).replaceAll("-Base-$1");
        if (checkExists(seasonFolder, altVariant1)) return altVariant1;

        String altVariant2 = PATTERN_ALT_VAR2.matcher(imageBaseName).replaceAll("-Base-$1");
        if (checkExists(seasonFolder, altVariant2)) return altVariant2;

        return imageBaseName;
    }

    private static boolean checkExists(String seasonFolder, String name) {
        Set<String> keys = getExistingImageKeys();
        String prefix = seasonFolder.toLowerCase() + "/" + name.toLowerCase() + "-front";
        return keys.contains(prefix + ".jpg") || keys.contains(prefix + ".png") || keys.contains(prefix + ".avif");
    }

    /** Returns {@code true} when at least one image file has been indexed under {@code images/} or {@code output/images/}. */
    public static boolean hasAnyImagesIndexed() {
        return !getExistingImageKeys().isEmpty();
    }

    /**
     * Checks whether a specific card scan ({@code front} or {@code back}) actually exists on disk
     * in {@code images/} or {@code output/images/}.
     */
    public static boolean hasScanOnDisk(String seasonFolder, String resolvedImageBase, String side) {
        if (seasonFolder == null || resolvedImageBase == null || seasonFolder.isBlank() || resolvedImageBase.isBlank()) {
            return false;
        }
        String s = (side == null || side.isBlank()) ? "front" : side.toLowerCase();
        Set<String> keys = getExistingImageKeys();
        String prefix = seasonFolder.toLowerCase() + "/" + resolvedImageBase.toLowerCase() + "-" + s;
        return keys.contains(prefix + ".avif") || keys.contains(prefix + ".jpg") || keys.contains(prefix + ".png");
    }

    /**
     * Like {@link #hasScanOnDisk}, except returns {@code true} when no image directories are indexed at all
     * (e.g., headless CI environments without the gitignored {@code images/} directory).
     */
    public static boolean hasScanOrUnindexed(String seasonFolder, String resolvedImageBase, String side) {
        if (!hasAnyImagesIndexed()) {
            return true;
        }
        return hasScanOnDisk(seasonFolder, resolvedImageBase, side);
    }

    /**
     * Checks whether a card scan exists for the given output directory.
     *
     * <p>For the default {@code output/} directory, delegates to {@link #hasScanOrUnindexed}.
     * For isolated temp directories (unit tests), returns {@code true} when {@code outputDir/images/}
     * does not exist so synthetic tests without materialized scan files stay unaffected, and checks
     * disk files inside {@code outputDir/images/} when it does exist.
     */
    public static boolean scanExistsForOutputDir(
            Path outputDir, String seasonFolder, String resolvedImageBase, String side) {
        if (outputDir == null
                || outputDir.toAbsolutePath().normalize().equals(Paths.get("output").toAbsolutePath().normalize())) {
            return hasScanOrUnindexed(seasonFolder, resolvedImageBase, side);
        }
        Path imagesDir = outputDir.resolve("images");
        if (!Files.isDirectory(imagesDir)) {
            return true;
        }
        if (seasonFolder == null || resolvedImageBase == null || seasonFolder.isBlank() || resolvedImageBase.isBlank()) {
            return false;
        }
        String s = (side == null || side.isBlank()) ? "front" : side.toLowerCase();
        Path seasonDir = imagesDir.resolve(seasonFolder);
        return Files.exists(seasonDir.resolve(resolvedImageBase + "-" + s + ".avif"))
                || Files.exists(seasonDir.resolve(resolvedImageBase + "-" + s + "-400w.avif"))
                || Files.exists(seasonDir.resolve(resolvedImageBase + "-" + s + "-200w.avif"))
                || Files.exists(seasonDir.resolve(resolvedImageBase + "-" + s + ".jpg"));
    }

    private static final Map<String, Boolean> ORIENTATION_CACHE = new ConcurrentHashMap<>();

    public static boolean isImageLandscape(String seasonFolder, String imageBaseName) {
        return isImageLandscape(seasonFolder, imageBaseName, "front");
    }

    public static boolean isImageLandscape(String seasonFolder, String imageBaseName, String side) {
        if (seasonFolder == null || imageBaseName == null) return false;
        String s = (side == null || side.isBlank()) ? "front" : side.toLowerCase();
        String cacheKey = seasonFolder + ":" + imageBaseName + ":" + s;
        return ORIENTATION_CACHE.computeIfAbsent(cacheKey, k -> {
            Path[] candidates = {
                    Paths.get("images", seasonFolder, imageBaseName + "-" + s + ".jpg"),
                    Paths.get("images", seasonFolder, imageBaseName + "-" + s + ".png"),
                    Paths.get("images", seasonFolder, imageBaseName + "-" + s + ".avif"),
                    Paths.get("output", "images", seasonFolder, imageBaseName + "-" + s + "-400w.avif")
            };
            for (Path p : candidates) {
                if (Files.exists(p)) {
                    try {
                        try (var iis = javax.imageio.ImageIO.createImageInputStream(p.toFile())) {
                            if (iis != null) {
                                var readers = javax.imageio.ImageIO.getImageReaders(iis);
                                if (readers.hasNext()) {
                                    var reader = readers.next();
                                    try {
                                        reader.setInput(iis);
                                        int w = reader.getWidth(0);
                                        int h = reader.getHeight(0);
                                        return w > h;
                                    } finally {
                                        reader.dispose();
                                    }
                                }
                            }
                        }
                        var img = javax.imageio.ImageIO.read(p.toFile());
                        if (img != null) {
                            return img.getWidth() > img.getHeight();
                        }
                    } catch (Exception ex) {
                        log.debug("Could not read image dimensions for orientation check ({}): {}", p, ex.getMessage());
                    }
                }
            }
            return false;
        });
    }
}
