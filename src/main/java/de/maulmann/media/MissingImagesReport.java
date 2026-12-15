package de.maulmann.media;


import de.maulmann.core.CardUtils;
import de.maulmann.model.CardData;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes {@code MissingImages.txt}: cards without front/back scans plus orphaned files in {@code images/}.
 *
 * <p>Extracted from {@code CardPageGenerator} without changing the report format.
 */
public final class MissingImagesReport {

    private static final Logger log = LoggerFactory.getLogger(MissingImagesReport.class);

    private static final Pattern SEASON_YEAR_PATTERN = Pattern.compile("(?i)\\b((?:19|20)\\d{2}(?:-\\d{2})?)\\b");
    private static final String[] STANDARD_IMAGE_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".avif", ".gif", ".bmp"};
    private static final String[] CHECK_IMAGE_EXTENSIONS = {".avif", ".jpg", ".jpeg", ".png", ".webp"};

    private MissingImagesReport() {}

    public static void generate(List<CardData> cards) {
        if (cards == null || cards.isEmpty()) return;

        Map<String, List<String>> missingBySeason = new TreeMap<>();
        int totalFrontMissing = 0;
        int totalBackMissing = 0;

        String[] extensions = CHECK_IMAGE_EXTENSIONS;
        Set<String> validImageKeys = new HashSet<>();

        for (CardData c : cards) {
            String seasonFolder = c.seasonFolder != null ? c.seasonFolder : "Unknown_Season";
            String rawImageBase = c.getRawImageBase();
            String resolvedImageBase = CardImageResolver.resolveDiskImageBase(seasonFolder, rawImageBase, c);

            addCandidateImageKeys(validImageKeys, seasonFolder, rawImageBase);
            addCandidateImageKeys(validImageKeys, seasonFolder, resolvedImageBase);
            if (c.isGraded()) {
                String gradingCo = c.get("Grading Co.");
                String grade = c.get("Grade");
                if (CardUtils.isValidForDisplay(gradingCo) && CardUtils.isValidForDisplay(grade)) {
                    String suffix = "-" + CardData.cleanFilename(gradingCo) + "-" + CardData.cleanFilename(grade);
                    if (rawImageBase.endsWith(suffix)) {
                        String baseWithoutGrading = rawImageBase.substring(0, rawImageBase.length() - suffix.length());
                        addCandidateImageKeys(validImageKeys, seasonFolder, baseWithoutGrading);
                    }
                }
            }

            boolean frontExists = checkSideImageExists(seasonFolder, resolvedImageBase, "front", extensions);
            boolean backExists = checkSideImageExists(seasonFolder, resolvedImageBase, "back", extensions);

            if (!frontExists || !backExists) {
                String player = c.get("Player");
                String season = c.get("Season");
                String brand = c.get("Brand");
                String variant = c.get("Variant");
                String num = c.get("Number");
                String serial = c.get("Serial");

                StringBuilder desc = new StringBuilder();
                if (CardUtils.isValidForDisplay(player)) desc.append(player);
                if (CardUtils.isValidForDisplay(season)) desc.append(" - ").append(season);
                if (CardUtils.isValidForDisplay(brand)) desc.append(" ").append(brand);
                if (CardUtils.isValidForDisplay(variant) && !variant.equalsIgnoreCase("Base")) desc.append(" ").append(variant);
                if (CardUtils.isValidForDisplay(num)) desc.append(" #").append(num);
                if (CardUtils.isValidForDisplay(serial) && !serial.equals("0")) desc.append(" (sn").append(serial.replace("#", "").replace("/", "-")).append(")");

                List<String> seasonList = missingBySeason.computeIfAbsent(seasonFolder, k -> new ArrayList<>());

                if (!frontExists) {
                    totalFrontMissing++;
                    seasonList.add("[MISSING FRONT] " + desc + " (Expected: " + resolvedImageBase + "-front)");
                }
                if (!backExists) {
                    totalBackMissing++;
                    seasonList.add("[MISSING BACK]  " + desc + " (Expected: " + resolvedImageBase + "-back)");
                }
            }
        }

        List<String> reportLines = new ArrayList<>();
        reportLines.add("================================================================================");
        reportLines.add("MISSING IMAGES SUMMARY REPORT");
        reportLines.add("Total Missing Entries: " + (totalFrontMissing + totalBackMissing) + " (Front: " + totalFrontMissing + ", Back: " + totalBackMissing + ")");
        reportLines.add("================================================================================");
        reportLines.add("");

        for (Map.Entry<String, List<String>> entry : missingBySeason.entrySet()) {
            reportLines.add("--- SEASON: " + entry.getKey() + " (" + entry.getValue().size() + " missing) ---");
            reportLines.addAll(entry.getValue());
            reportLines.add("");
        }

        // Audit images/ directory for unlinked / orphaned files ("Karteileichen")
        Map<String, List<String>> unlinkedByFolder = new TreeMap<>();
        int totalUnlinked = 0;
        Path imagesDir = Paths.get("images");

        if (Files.exists(imagesDir)) {
            try (Stream<Path> stream = Files.walk(imagesDir)) {
                List<Path> files = stream.filter(Files::isRegularFile).sorted().toList();
                for (Path p : files) {
                    String fileName = p.getFileName().toString();
                    if (fileName.startsWith(".")) continue;

                    Path rel = imagesDir.relativize(p);
                    String folder = rel.getNameCount() >= 2 ? rel.getName(0).toString() : "ROOT";

                    String lowerName = fileName.toLowerCase();
                    String stem = null;
                    for (String ext : STANDARD_IMAGE_EXTENSIONS) {
                        if (lowerName.endsWith(ext)) {
                            // Check for consecutive dots like ..jpg
                            if (!lowerName.endsWith(".." + ext.substring(1))) {
                                stem = fileName.substring(0, fileName.length() - ext.length());
                            }
                            break;
                        }
                    }

                    String reason;
                    if (rel.getNameCount() < 2) {
                        reason = "[MISPLACED ROOT FILE] File located directly in images/ root instead of a season folder";
                    } else if (stem == null) {
                        reason = "[INVALID EXTENSION / BACKUP] File has invalid or backup extension: " + fileName;
                    } else {
                        String key = folder.toLowerCase() + "/" + stem.toLowerCase();
                        if (!validImageKeys.contains(key)) {
                            var matcher = SEASON_YEAR_PATTERN.matcher(fileName);
                            String detectedSeason = null;
                            while (matcher.find()) {
                                String s = matcher.group(1);
                                if (!s.equalsIgnoreCase(folder)) {
                                    detectedSeason = s;
                                }
                            }
                            if (detectedSeason != null) {
                                reason = "[WRONG SEASON FOLDER] In folder '" + folder + "', but filename indicates season '" + detectedSeason + "'";
                            } else {
                                reason = "[UNLINKED SOURCE IMAGE] No matching card found in collection dataset";
                            }
                        } else {
                            continue;
                        }
                    }

                    totalUnlinked++;
                    unlinkedByFolder.computeIfAbsent(folder, k -> new ArrayList<>())
                            .add(reason + " -> " + rel.toString().replace('\\', '/'));
                }
            } catch (IOException e) {
                log.warn("Could not audit unlinked source images in {}: {}", imagesDir, e.getMessage());
            }
        }

        reportLines.add("================================================================================");
        reportLines.add("UNLINKED / ORPHANED SOURCE IMAGES (images/ directory)");
        if (totalUnlinked == 0) {
            reportLines.add("Total Unlinked Files: 0 (All source images successfully match cards in collection)");
            reportLines.add("================================================================================");
        } else {
            reportLines.add("Total Unlinked Files: " + totalUnlinked);
            reportLines.add("Files in source images/ directory without matching cards (possible typos,");
            reportLines.add("obsolete backup files, wrong season folder, or uncataloged scans):");
            reportLines.add("================================================================================");
            reportLines.add("");

            for (Map.Entry<String, List<String>> entry : unlinkedByFolder.entrySet()) {
                reportLines.add("--- FOLDER: " + entry.getKey() + " (" + entry.getValue().size() + " unlinked) ---");
                reportLines.addAll(entry.getValue());
                reportLines.add("");
            }
        }

        try {
            Path outPath = Paths.get("output", "MissingImages.txt");
            if (outPath.getParent() != null) {
                Files.createDirectories(outPath.getParent());
            }
            Path rootPath = Paths.get("MissingImages.txt");
            Files.write(outPath, reportLines, StandardCharsets.UTF_8);
            Files.write(rootPath, reportLines, StandardCharsets.UTF_8);
            log.info("Saved MissingImages.txt with {} missing entries across {} seasons and {} unlinked source files.",
                    (totalFrontMissing + totalBackMissing), missingBySeason.size(), totalUnlinked);
        } catch (IOException e) {
            log.error("Failed to write MissingImages.txt", e);
        }
    }

    private static void addCandidateImageKeys(Set<String> set, String season, String base) {
        if (base == null || base.isBlank()) return;
        String seasonLower = season.toLowerCase();
        String baseLower = base.toLowerCase();

        set.add(seasonLower + "/" + baseLower + "-front");
        set.add(seasonLower + "/" + baseLower + "-back");

        if (base.contains("-sn")) {
            String altBase = CardImageResolver.PATTERN_ALT_BASE.matcher(base).replaceAll("-sn$1");
            set.add(seasonLower + "/" + altBase.toLowerCase() + "-front");
            set.add(seasonLower + "/" + altBase.toLowerCase() + "-back");

            String altBaseNoZero = CardImageResolver.PATTERN_ALT_BASE_NO_ZERO.matcher(altBase).replaceAll("-sn$1$2");
            set.add(seasonLower + "/" + altBaseNoZero.toLowerCase() + "-front");
            set.add(seasonLower + "/" + altBaseNoZero.toLowerCase() + "-back");

            String altBaseNegative = CardImageResolver.PATTERN_ALT_BASE_NEG.matcher(base).replaceAll("-sn$1");
            set.add(seasonLower + "/" + altBaseNegative.toLowerCase() + "-front");
            set.add(seasonLower + "/" + altBaseNegative.toLowerCase() + "-back");
        }

        String altVar1 = CardImageResolver.PATTERN_ALT_VAR1.matcher(base).replaceAll("-Base-$1");
        set.add(seasonLower + "/" + altVar1.toLowerCase() + "-front");
        set.add(seasonLower + "/" + altVar1.toLowerCase() + "-back");

        String altVar2 = CardImageResolver.PATTERN_ALT_VAR2.matcher(base).replaceAll("-Base-$1");
        set.add(seasonLower + "/" + altVar2.toLowerCase() + "-front");
        set.add(seasonLower + "/" + altVar2.toLowerCase() + "-back");
    }

    private static boolean checkSideImageExists(String seasonFolder, String imageBaseName, String side, String[] extensions) {
        Set<String> keys = CardImageResolver.getExistingImageKeys();
        String prefix = seasonFolder.toLowerCase() + "/" + imageBaseName.toLowerCase() + "-" + side.toLowerCase();
        for (String ext : extensions) {
            String target = prefix + ext.toLowerCase();
            if (keys.contains(target) || keys.contains(prefix + "-200w" + ext.toLowerCase())) {
                return true;
            }
        }
        return false;
    }
}
