package de.maulmann.seo;


import com.fasterxml.jackson.databind.node.ObjectNode;
import de.maulmann.core.CardUtils;
import de.maulmann.core.SharedTemplates;
import de.maulmann.core.TimestampTracker;
import de.maulmann.model.CardData;
import freemarker.template.Configuration;
import freemarker.template.Template;
import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jsoup.nodes.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Refactored XML Sitemap Generator.
 * Implements a high-performance hierarchical Sitemap Index (sitemap.xml)
 * with dynamic <lastmod> timestamps per URL and specialized sub-sitemaps.
 */
public class SitemapGenerator {

    private static final Logger log = LoggerFactory.getLogger(SitemapGenerator.class);
    private static final Configuration fmConfig = CardUtils.getFreeMarkerConfig();
    private static final String BASE_URL = CardUtils.BASE_URL;
    private static final String OUTPUT_DIR = "output";

    /** Immutable, thread-safe replacements for the former per-call SimpleDateFormat instances (all UTC, Locale.US). */
    static final DateTimeFormatter ISO_DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US).withZone(ZoneOffset.UTC);
    static final DateTimeFormatter RFC_822 =
            DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).withZone(ZoneOffset.UTC);

    /** Converts a {@code yyyy-MM-dd} date to an RFC 822 timestamp at 00:00:00 UTC. */
    static String isoDateToRfc822(String isoDate) {
        return RFC_822.format(LocalDate.parse(isoDate).atStartOfDay(ZoneOffset.UTC));
    }

    private static final Pattern PATTERN_NON_DIGITS = Pattern.compile("[^0-9]");
    private static final Pattern PATTERN_NON_SLUG_CHARS = Pattern.compile("[^a-z0-9\\-]");

    public static void main(String[] args) {
        generate();
    }

    private static TimestampTracker timestampTracker;

    /** Tracker used for stable per-page dates; package-visible for {@link SitemapCollector}. */
    static TimestampTracker currentTimestampTracker() {
        return timestampTracker;
    }

    public static void setTimestampTracker(TimestampTracker tracker) {
        timestampTracker = tracker;
    }

    public record ImageEntry(String loc, String title, String caption) {}

    public record SitemapUrlEntry(
            String relativePath,
            String loc,
            String lastModDate,
            String changeFreq,
            String priority,
            List<ImageEntry> images
    ) {}

    public record ChildSitemapInfo(String fileName, String maxLastMod) {}

    public static void generate() {
        generate(null);
    }

    public static void generate(List<CardData> inMemoryCards) {
        try {
            log.info("Generating best-in-class robots.txt...");
            SiteDiscoveryFiles.generateRobotsTxt();

            Path outputDirPath = Paths.get(OUTPUT_DIR);
            deleteStaleSitemapFiles(outputDirPath);

            log.info("Generating sitemaps...");
            SitemapCollector collected = new SitemapCollector(outputDirPath, ISO_DATE.format(Instant.now()));

            // 1. Core HTML pages are always read from disk (~10 files)
            collected.collectCorePages();

            // 2. Cards: in-memory when available, otherwise scan the generated pages on disk
            if (inMemoryCards != null && !inMemoryCards.isEmpty()) {
                log.info("Processing {} card pages in memory for sitemaps...", inMemoryCards.size());
                for (CardData c : inMemoryCards) {
                    collected.collectCard(c);
                }
            } else {
                collected.collectCardsFromDisk();
            }

            List<ChildSitemapInfo> childSitemaps = writeSitemaps(collected);

            log.info("Sitemap Index & Sub-Sitemaps successfully generated!");
            log.info("   > Total Sub-Sitemaps: {}", childSitemaps.size());
            log.info("   > Images added: {}", collected.imagesAdded());

            generateHtmlSitemap(collected.coreLinks(), collected.seasonGroups(), timestampTracker);
            SiteDiscoveryFiles.generateLlmsTxt(inMemoryCards);
            SiteDiscoveryFiles.generateLlmsFullTxt(inMemoryCards);
            SiteDiscoveryFiles.generateRssFeed(inMemoryCards, timestampTracker);

        } catch (Exception e) {
            log.error("Failed to generate Sitemap: {}", e.getMessage(), e);
        }
    }

    private static void deleteStaleSitemapFiles(Path outputDirPath) throws IOException {
        log.info("Cleaning up old sitemap files...");
        if (!Files.exists(outputDirPath)) {
            return;
        }
        try (Stream<Path> sitemapFiles = Files.list(outputDirPath)) {
            sitemapFiles.filter(p -> p.getFileName().toString().startsWith("sitemap") &&
                                    (p.getFileName().toString().endsWith(".gz")
                                            || p.getFileName().toString().endsWith(".br")
                                            || p.getFileName().toString().endsWith(".xml")))
                        .forEach(p -> {
                            try { Files.deleteIfExists(p); } catch (Exception ex) { log.warn("Could not delete old sitemap file {}: {}", p, ex.getMessage()); }
                        });
        }
    }

    /** Writes sitemap-main, sitemap-highlights, the per-group card sitemaps and the root index. */
    private static List<ChildSitemapInfo> writeSitemaps(SitemapCollector collected) throws IOException {
        List<ChildSitemapInfo> childSitemaps = new ArrayList<>();

        // 1. Generate sitemap-main.xml
        if (!collected.mainEntries().isEmpty()) {
            childSitemaps.add(SitemapXmlWriter.writeSubSitemap("sitemap-main.xml", collected.mainEntries()));
        }

        // 2. Generate sitemap-highlights.xml
        if (!collected.highlightEntries().isEmpty()) {
            childSitemaps.add(SitemapXmlWriter.writeSubSitemap("sitemap-highlights.xml", collected.highlightEntries()));
        }

        // 3. Generate sitemap-cards-[group].xml
        for (Map.Entry<String, List<SitemapUrlEntry>> entry : collected.cardGroupEntries().entrySet()) {
            String fileName = "sitemap-cards-" + sanitizeFilename(entry.getKey()) + ".xml";
            childSitemaps.add(SitemapXmlWriter.writeSubSitemap(fileName, entry.getValue()));
        }

        // 4. Generate Root sitemap.xml (Sitemap Index)
        SitemapXmlWriter.writeSitemapIndex("sitemap.xml", childSitemaps);
        return childSitemaps;
    }

    /** Public entry point kept for API stability; the implementation lives in {@link SiteDiscoveryFiles}. */
    public static void generateLlmsTxt() {
        SiteDiscoveryFiles.generateLlmsTxt(null);
    }

    /** Public entry point kept for API stability; the implementation lives in {@link SiteDiscoveryFiles}. */
    public static void generateLlmsTxt(List<CardData> inMemoryCards) {
        SiteDiscoveryFiles.generateLlmsTxt(inMemoryCards);
    }

    /** Public entry point kept for API stability; the implementation lives in {@link SitemapImageResolver}. */
    public static String extractHighestResCandidate(String srcset) {
        return SitemapImageResolver.extractHighestResCandidate(srcset);
    }

    public static boolean isHighlightCard(CardData c) {
        if (c == null) return false;
        String pathLower = c.fullRelativePath.toLowerCase();
        if (pathLower.contains("flawless")) return true;

        String printRunStr = c.get("Print Run");
        if (printRunStr.isEmpty()) printRunStr = c.get("Serial/Print Run");
        if (printRunStr.isEmpty()) printRunStr = c.get("Serial");

        String variant = c.get("Variant").toLowerCase();
        String auto = c.get("Autograph").toLowerCase();

        if (variant.contains("1/1") || variant.contains("superfractor") || variant.contains("masterpiece") ||
            variant.contains("logoman") || variant.contains("frozenfractor")) {
            return true;
        }

        if (!printRunStr.isEmpty()) {
            try {
                String cleanRun = printRunStr;
                if (cleanRun.contains("/")) {
                    cleanRun = cleanRun.substring(cleanRun.lastIndexOf("/") + 1).trim();
                }
                int run = Integer.parseInt(PATTERN_NON_DIGITS.matcher(cleanRun).replaceAll(""));
                if (run > 0 && run <= 5) {
                    return true;
                }
                if (auto.equalsIgnoreCase("yes") && run <= 25) {
                    return true;
                }
            } catch (NumberFormatException ignored) {}
        }

        return auto.equalsIgnoreCase("yes") && (variant.contains("patch") || variant.contains("ruby") || variant.contains("pmg"));
    }

    static boolean isHighlightCard(Document doc, String relativePath) {
        if (doc == null) return false;
        String pathLower = relativePath.toLowerCase();
        if (pathLower.contains("flawless")) return true;

        String printRunStr = HtmlSpecs.getSpecValue(doc, "Print Run");
        if (printRunStr.isEmpty()) printRunStr = HtmlSpecs.getSpecValue(doc, "Serial/Print Run");
        if (printRunStr.isEmpty()) printRunStr = HtmlSpecs.getSpecValue(doc, "Serial");

        String variant = HtmlSpecs.getSpecValue(doc, "Variant").toLowerCase();
        String auto = HtmlSpecs.getSpecValue(doc, "Autograph").toLowerCase();

        if (variant.contains("1/1") || variant.contains("superfractor") || variant.contains("masterpiece") ||
            variant.contains("logoman") || variant.contains("frozenfractor")) {
            return true;
        }

        if (!printRunStr.isEmpty()) {
            try {
                String cleanRun = printRunStr;
                if (cleanRun.contains("/")) {
                    cleanRun = cleanRun.substring(cleanRun.lastIndexOf("/") + 1).trim();
                }
                int run = Integer.parseInt(PATTERN_NON_DIGITS.matcher(cleanRun).replaceAll(""));
                if (run > 0 && run <= 5) {
                    return true;
                }
                if (auto.equalsIgnoreCase("yes") && run <= 25) {
                    return true;
                }
            } catch (NumberFormatException ignored) {}
        }

        return auto.equalsIgnoreCase("yes") && (variant.contains("patch") || variant.contains("ruby") || variant.contains("pmg"));
    }

    static String extractGroupName(String relativePath) {
        String[] parts = relativePath.split("/");
        if (parts.length >= 3) {
            return parts[1];
        }
        return "general";
    }

    private static String sanitizeFilename(String raw) {
        String step1 = PATTERN_NON_SLUG_CHARS.matcher(raw.toLowerCase()).replaceAll("-");
        String step2 = CardUtils.HYPHEN_RUNS.matcher(step1).replaceAll("-");
        return CardUtils.EDGE_HYPHENS.matcher(step2).replaceAll("");
    }

    private static void generateHtmlSitemap(List<Map<String, String>> coreLinks, Map<String, List<Map<String, String>>> seasonGroups, TimestampTracker timestampTracker) {
        try {
            log.info("Generating sitemap.html...");

            Map<String, Object> data = new HashMap<>();

            String title = "HTML Sitemap | Juwan Howard Private Collection";
            int totalCardPages = seasonGroups.values().stream().mapToInt(List::size).sum();
            String description = "An organized overview of all pages in the Juwan Howard Super Collector private collection, including "
                    + String.format(Locale.US, "%,d", totalCardPages) + " unique trading cards.";

            String headHtml = SharedTemplates.getHead(title, description, "", "sitemap.html", CardUtils.DEFAULT_IMAGE);
            String topNavHtml = SharedTemplates.getTopNav("", "sitemap");

            List<Map<String, String>> breadcrumbItems = new ArrayList<>();
            breadcrumbItems.add(Map.of("name", "Home", "link", "index.html"));
            breadcrumbItems.add(Map.of("name", "Sitemap", "link", ""));
            data.put("breadcrumbHtml", SharedTemplates.getBreadcrumb(breadcrumbItems));

            String footerHtml = SharedTemplates.getFooter("");

            List<Map<String, String>> bcItems = new ArrayList<>();
            bcItems.add(Map.of("name", "Home", "link", BASE_URL + "/"));
            bcItems.add(Map.of("name", "Sitemap", "link", BASE_URL + "/sitemap.html"));

            ObjectNode sitemapPage = JsonLd.object();
            sitemapPage.put("@type", "WebPage");
            sitemapPage.put("@id", BASE_URL + "/sitemap.html");
            sitemapPage.put("url", BASE_URL + "/sitemap.html");
            sitemapPage.put("name", title);
            sitemapPage.put("description", description);
            sitemapPage.set("publisher", JsonLd.person("Mauli Maulmann", null));

            String jsonLd = JsonLd.scriptBlock(
                    JsonLd.LD_JSON_OPEN,
                    JsonLd.graph(JsonLd.breadcrumb(bcItems, BASE_URL + "/sitemap.html#breadcrumb"), sitemapPage));

            data.put("headHtml", headHtml);
            data.put("jsonLd", jsonLd);
            data.put("topNavHtml", topNavHtml);
            data.put("footerHtml", footerHtml);

            data.put("coreLinks", coreLinks);

            List<Map<String, Object>> cardSeasons = new ArrayList<>();
            for (Map.Entry<String, List<Map<String, String>>> entry : seasonGroups.entrySet()) {
                Map<String, List<Map<String, String>>> bySet = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                for (Map<String, String> link : entry.getValue()) {
                    String setName = link.getOrDefault("setName", "");
                    if (setName == null || setName.isBlank()) {
                        String company = link.getOrDefault("company", "").trim();
                        String brand = link.getOrDefault("brand", "").trim();
                        if (!company.isEmpty() && !brand.isEmpty()) {
                            setName = brand.toLowerCase().startsWith(company.toLowerCase()) ? brand : company + " " + brand;
                        } else if (!brand.isEmpty()) {
                            setName = brand;
                        } else if (!company.isEmpty()) {
                            setName = company;
                        } else {
                            setName = "Other Sets";
                        }
                    }
                    bySet.computeIfAbsent(setName, k -> new ArrayList<>()).add(link);
                }

                List<Map<String, Object>> setGroups = new ArrayList<>();
                for (Map.Entry<String, List<Map<String, String>>> setEntry : bySet.entrySet()) {
                    Map<String, Object> setMap = new HashMap<>();
                    setMap.put("name", setEntry.getKey());
                    setMap.put("count", setEntry.getValue().size());
                    setMap.put("links", setEntry.getValue());
                    setGroups.add(setMap);
                }

                Map<String, Object> seasonMap = new HashMap<>();
                seasonMap.put("id", "season-" + sanitizeFilename(entry.getKey()));
                seasonMap.put("name", "Season " + entry.getKey());
                seasonMap.put("shortName", entry.getKey());
                seasonMap.put("count", entry.getValue().size());
                seasonMap.put("sets", setGroups);
                seasonMap.put("links", entry.getValue());
                cardSeasons.add(seasonMap);
            }
            data.put("cardSeasons", cardSeasons);

            Template template = fmConfig.getTemplate("sitemap.ftlh");
            File outFile = new File(OUTPUT_DIR + "/sitemap.html");

            StringWriter sw = new StringWriter(524288);
            template.process(data, sw);
            String finalHtml = sw.toString();

            if (timestampTracker != null && finalHtml.contains("[[STABLE_TIME]]")) {
                String stableTime = timestampTracker.getStableTimestamp("sitemap.html", finalHtml);
                finalHtml = finalHtml.replace("[[STABLE_TIME]]", stableTime);
            } else {
                finalHtml = finalHtml.replace("[[STABLE_TIME]]", SharedTemplates.getTimestamp());
            }

            Files.writeString(outFile.toPath(), finalHtml, StandardCharsets.UTF_8);
            log.info("Sitemap.html successfully generated!");
        } catch (Exception e) {
            log.error("Failed to generate HTML Sitemap: {}", e.getMessage(), e);
        }
    }

}
