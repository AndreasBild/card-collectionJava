package de.maulmann;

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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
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
        AtomicInteger imagesAdded = new AtomicInteger(0);
        AtomicInteger imagesMissing = new AtomicInteger(0);

        List<Map<String, String>> coreLinks = new ArrayList<>();
        Map<String, List<Map<String, String>>> seasonGroups = new TreeMap<>();

        try {
            log.info("Generating best-in-class robots.txt...");
            SiteDiscoveryFiles.generateRobotsTxt();

            log.info("Cleaning up old sitemap files...");
            Path outputDirPath = Paths.get(OUTPUT_DIR);
            if (Files.exists(outputDirPath)) {
                try (Stream<Path> sitemapFiles = Files.list(outputDirPath)) {
                    sitemapFiles.filter(p -> p.getFileName().toString().startsWith("sitemap") &&
                                            (p.getFileName().toString().endsWith(".gz") || p.getFileName().toString().endsWith(".xml")))
                                .forEach(p -> {
                                    try { Files.deleteIfExists(p); } catch (Exception ex) { log.warn("Could not delete old sitemap file {}: {}", p, ex.getMessage()); }
                                });
                }
            }

            log.info("Generating sitemaps...");

            String todayIso = ISO_DATE.format(Instant.now());

            List<SitemapUrlEntry> mainEntries = new ArrayList<>();
            List<SitemapUrlEntry> highlightEntries = new ArrayList<>();
            Map<String, List<SitemapUrlEntry>> cardGroupEntries = new TreeMap<>();

            // 1. Process Core HTML Files (always from disk, ~10 files)
            List<Path> corePaths = new ArrayList<>();
            if (Files.exists(outputDirPath)) {
                try (Stream<Path> paths = Files.list(outputDirPath)) {
                    paths.filter(Files::isRegularFile)
                            .filter(p -> p.toString().endsWith(".html"))
                            .sorted()
                            .forEach(corePaths::add);
                }
            }

            for (Path path : corePaths) {
                String relativePath = outputDirPath.relativize(path).toString().replace("\\", "/");
                String loc = BASE_URL + "/" + relativePath;
                if (loc.endsWith("/index.html")) {
                    loc = loc.replace("/index.html", "/");
                }

                String lastModDate;
                if (timestampTracker != null) {
                    lastModDate = timestampTracker.getIsoDate(relativePath);
                } else {
                    try {
                        lastModDate = ISO_DATE.format(Files.getLastModifiedTime(path).toInstant());
                    } catch (Exception e) {
                        lastModDate = todayIso;
                    }
                }

                List<ImageEntry> images = new ArrayList<>();
                try {
                    Document doc = Jsoup.parse(path.toFile(), "UTF-8");
                    String pageTitle = doc.title();
                    if (pageTitle.contains("|")) {
                        pageTitle = pageTitle.split("\\|")[0].trim();
                    }
                    if (pageTitle.isEmpty()) pageTitle = relativePath;

                    Map<String, String> linkMap = new HashMap<>();
                    linkMap.put("url", relativePath);
                    linkMap.put("text", pageTitle);
                    coreLinks.add(linkMap);

                    // Extract core page images
                    Set<String> processedImageUrls = new HashSet<>();
                    for (Element img : doc.select("img")) {
                        String src = img.attr("src");
                        if (src.isEmpty() || src.startsWith("data:")) continue;
                        String absLoc = SitemapImageResolver.resolveImageLoc(relativePath, src);
                        String highRes = SitemapImageResolver.toHighResLoc(absLoc);
                        if (!highRes.isEmpty() && processedImageUrls.add(highRes)) {
                            String imgTitle = img.attr("title").trim();
                            images.add(new ImageEntry(highRes, imgTitle.isEmpty() ? pageTitle : imgTitle, pageTitle));
                            imagesAdded.incrementAndGet();
                        }
                    }
                } catch (IOException e) {
                    log.error("Could not parse core page {}: {}", path, e.getMessage());
                }

                mainEntries.add(new SitemapUrlEntry(relativePath, loc, lastModDate, "daily", "1.0", images));
            }

            // 2. Process Cards (In-Memory if available, fallback to Disk walk)
            if (inMemoryCards != null && !inMemoryCards.isEmpty()) {
                log.info("Processing {} card pages in memory for sitemaps...", inMemoryCards.size());
                for (CardData c : inMemoryCards) {
                    String relativePath = c.fullRelativePath;
                    String loc = BASE_URL + "/" + relativePath;

                    String lastModDate;
                    if (timestampTracker != null) {
                        lastModDate = timestampTracker.getIsoDate(relativePath);
                    } else {
                        lastModDate = todayIso;
                    }

                    String h1Title = CardPageGenerator.generateH1(c);
                    String rawImageBase = c.filenameBase.contains("-") ? c.filenameBase.substring(0, c.filenameBase.lastIndexOf("-")) : c.filenameBase;
                    String resolvedImageBase = CardPageGenerator.resolveDiskImageBase(c.seasonFolder, rawImageBase, c);

                    String frontImgUrl = BASE_URL + "/images/" + c.seasonFolder + "/" + resolvedImageBase + "-front.avif";
                    String backImgUrl = BASE_URL + "/images/" + c.seasonFolder + "/" + resolvedImageBase + "-back.avif";

                    List<ImageEntry> images = new ArrayList<>();
                    images.add(new ImageEntry(frontImgUrl, h1Title + " (Front Scan)", h1Title));
                    images.add(new ImageEntry(backImgUrl, h1Title + " (Back Scan)", h1Title));
                    imagesAdded.addAndGet(2);

                    // HTML Sitemap link
                    Map<String, String> linkMap = new HashMap<>();
                    linkMap.put("url", relativePath);
                    String player = c.get("Player");
                    String theme = c.get("Theme");
                    String variant = c.get("Variant");

                    linkMap.put("player", player);
                    linkMap.put("company", c.get("Company"));
                    linkMap.put("brand", c.get("Brand"));
                    linkMap.put("theme", theme);
                    linkMap.put("variant", variant);
                    linkMap.put("number", c.get("Number"));

                    linkMap.put("text", h1Title);

                    seasonGroups.computeIfAbsent(c.seasonFolder, k -> new ArrayList<>()).add(linkMap);

                    boolean isHighlight = isHighlightCard(c);
                    if (isHighlight) {
                        highlightEntries.add(new SitemapUrlEntry(relativePath, loc, lastModDate, "weekly", "0.9", images));
                    } else {
                        String groupName = c.seasonFolder;
                        cardGroupEntries.computeIfAbsent(groupName, k -> new ArrayList<>())
                                .add(new SitemapUrlEntry(relativePath, loc, lastModDate, "yearly", "0.5", images));
                    }
                }
            } else {
                // Fallback: Scan disk output/cards directory
                List<Path> allPaths = new ArrayList<>();
                if (Files.exists(outputDirPath)) {
                    try (Stream<Path> paths = Files.walk(outputDirPath)) {
                        paths.filter(Files::isRegularFile)
                                .filter(p -> p.toString().endsWith(".html"))
                                .forEach(allPaths::add);
                    }
                }

                for (Path path : allPaths) {
                    String relativePath = outputDirPath.relativize(path).toString().replace("\\", "/");
                    if (!relativePath.startsWith("cards/")) continue;
                    String loc = BASE_URL + "/" + relativePath;

                    String lastModDate;
                    if (timestampTracker != null) {
                        lastModDate = timestampTracker.getIsoDate(relativePath);
                    } else {
                        try {
                            lastModDate = ISO_DATE.format(Files.getLastModifiedTime(path).toInstant());
                        } catch (Exception e) {
                            lastModDate = todayIso;
                        }
                    }

                    List<ImageEntry> images = new ArrayList<>();
                    Document doc = null;
                    try {
                        doc = Jsoup.parse(path.toFile(), "UTF-8");
                        String pageTitle = doc.title();
                        if (pageTitle.contains("|")) {
                            pageTitle = pageTitle.split("\\|")[0].trim();
                        }
                        if (pageTitle.isEmpty()) pageTitle = relativePath;

                        Map<String, String> linkMap = new HashMap<>();
                        linkMap.put("url", relativePath);
                        linkMap.put("text", pageTitle);

                        String theme = HtmlSpecs.getSpecValue(doc, "Theme");
                        String variant = HtmlSpecs.getSpecValue(doc, "Variant");

                        linkMap.put("player", pageTitle);
                        linkMap.put("company", HtmlSpecs.getSpecValue(doc, "Manufacturer"));
                        linkMap.put("brand", HtmlSpecs.getSpecValue(doc, "Brand"));
                        linkMap.put("theme", theme);
                        linkMap.put("variant", variant);
                        linkMap.put("number", HtmlSpecs.getSpecValue(doc, "Card Number"));

                        StringBuilder anchorText = new StringBuilder(pageTitle);
                        List<String> extra = new ArrayList<>();
                        if (!theme.isEmpty() && !theme.equals("-") && !pageTitle.toLowerCase().contains(theme.toLowerCase())) {
                            extra.add(theme);
                        }
                        if (!variant.isEmpty() && !variant.equals("-") && !variant.equalsIgnoreCase("Base") && !pageTitle.toLowerCase().contains(variant.toLowerCase())) {
                            extra.add(variant);
                        }
                        if (!extra.isEmpty()) {
                            anchorText.append(" - ").append(String.join(" - ", extra));
                        }
                        linkMap.put("text", anchorText.toString());

                        String[] parts = relativePath.split("/");
                        if (parts.length >= 3) {
                            String season = parts[1];
                            seasonGroups.computeIfAbsent(season, k -> new ArrayList<>()).add(linkMap);
                        }

                        // Extract images
                        Set<String> processedImageUrls = new HashSet<>();
                        Elements pictureElements = doc.select("picture");
                        for (Element picture : pictureElements) {
                            Element img = picture.selectFirst("img");
                            String imgTitle = (img != null) ? img.attr("title").trim() : "";
                            String imgAlt = (img != null) ? img.attr("alt").trim() : "";

                            Element figcaption = picture.parents().select("figcaption").first();
                            String figText = (figcaption != null) ? figcaption.text().trim() : "";

                            String imageTitle = !imgTitle.isEmpty() ? imgTitle : pageTitle;
                            String imageCaption = !figText.isEmpty() ? figText : (!imgAlt.isEmpty() ? imgAlt : pageTitle);

                            String bestCandidate = "";
                            Elements sources = picture.select("source[srcset]");
                            for (Element source : sources) {
                                String candidate = SitemapImageResolver.extractHighestResCandidate(source.attr("srcset"));
                                if (!candidate.isEmpty()) {
                                    bestCandidate = candidate;
                                    break;
                                }
                            }
                            if (bestCandidate.isEmpty() && img != null) {
                                String srcset = img.attr("srcset");
                                if (!srcset.isEmpty()) {
                                    bestCandidate = SitemapImageResolver.extractHighestResCandidate(srcset);
                                } else {
                                    bestCandidate = img.attr("src");
                                }
                            }

                            if (!bestCandidate.isEmpty() && !bestCandidate.startsWith("data:")) {
                                String absLoc = SitemapImageResolver.resolveImageLoc(relativePath, bestCandidate);
                                String highResLoc = SitemapImageResolver.toHighResLoc(absLoc);
                                if (!highResLoc.isEmpty() && processedImageUrls.add(highResLoc)) {
                                    images.add(new ImageEntry(highResLoc, imageTitle, imageCaption));
                                    imagesAdded.incrementAndGet();
                                }
                            }
                        }

                        // Fallback for standalone <img> elements (not inside <picture>)
                        Elements standaloneImgs = doc.select("img");
                        for (Element img : standaloneImgs) {
                            if (img.parents().is("picture")) continue;

                            String src = img.attr("src");
                            String srcset = img.attr("srcset");
                            String bestCandidate = !srcset.isEmpty() ? SitemapImageResolver.extractHighestResCandidate(srcset) : src;
                            if (bestCandidate.isEmpty() || bestCandidate.startsWith("data:")) continue;

                            String absImageLoc = SitemapImageResolver.resolveImageLoc(relativePath, bestCandidate);
                            String highResLoc = SitemapImageResolver.toHighResLoc(absImageLoc);
                            if (highResLoc.isEmpty() || !processedImageUrls.add(highResLoc)) continue;

                            String imgTitle = img.attr("title").trim();
                            String imgAlt = img.attr("alt").trim();
                            String imageTitle = !imgTitle.isEmpty() ? imgTitle : pageTitle;
                            String imageCaption = !imgAlt.isEmpty() ? imgAlt : pageTitle;

                            images.add(new ImageEntry(highResLoc, imageTitle, imageCaption));
                            imagesAdded.incrementAndGet();
                        }
                    } catch (IOException e) {
                        log.error("Could not parse {}: {}", path, e.getMessage());
                    }

                    boolean isHighlight = isHighlightCard(doc, relativePath);
                    if (isHighlight) {
                        highlightEntries.add(new SitemapUrlEntry(relativePath, loc, lastModDate, "weekly", "0.9", images));
                    } else {
                        String groupName = extractGroupName(relativePath);
                        cardGroupEntries.computeIfAbsent(groupName, k -> new ArrayList<>())
                                .add(new SitemapUrlEntry(relativePath, loc, lastModDate, "yearly", "0.5", images));
                    }
                }
            }

            List<ChildSitemapInfo> childSitemaps = new ArrayList<>();

            // 1. Generate sitemap-main.xml
            if (!mainEntries.isEmpty()) {
                ChildSitemapInfo mainInfo = SitemapXmlWriter.writeSubSitemap("sitemap-main.xml", mainEntries);
                childSitemaps.add(mainInfo);
            }

            // 2. Generate sitemap-highlights.xml
            if (!highlightEntries.isEmpty()) {
                ChildSitemapInfo hInfo = SitemapXmlWriter.writeSubSitemap("sitemap-highlights.xml", highlightEntries);
                childSitemaps.add(hInfo);
            }

            // 3. Generate sitemap-cards-[group].xml
            for (Map.Entry<String, List<SitemapUrlEntry>> entry : cardGroupEntries.entrySet()) {
                String fileName = "sitemap-cards-" + sanitizeFilename(entry.getKey()) + ".xml";
                ChildSitemapInfo cInfo = SitemapXmlWriter.writeSubSitemap(fileName, entry.getValue());
                childSitemaps.add(cInfo);
            }

            // 4. Generate Root sitemap.xml (Sitemap Index)
            SitemapXmlWriter.writeSitemapIndex("sitemap.xml", childSitemaps);

            log.info("Sitemap Index & Sub-Sitemaps successfully generated!");
            log.info("   > Total Sub-Sitemaps: {}", childSitemaps.size());
            log.info("   > Images added: {}", imagesAdded.get());

            generateHtmlSitemap(coreLinks, seasonGroups, timestampTracker);
            SiteDiscoveryFiles.generateLlmsTxt(inMemoryCards);
            SiteDiscoveryFiles.generateLlmsFullTxt(inMemoryCards);
            SiteDiscoveryFiles.generateRssFeed(inMemoryCards, timestampTracker);

        } catch (Exception e) {
            log.error("Failed to generate Sitemap: {}", e.getMessage(), e);
        }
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

    private static boolean isHighlightCard(Document doc, String relativePath) {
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

    private static String extractGroupName(String relativePath) {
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
            String description = "An organized overview of all pages in the Juwan Howard Super Collector private collection, including over 1,000 unique trading cards.";

            String headHtml = SharedTemplates.getHead(title, description, "", "sitemap.html", FileGenerator.DEFAULT_IMAGE);
            String topNavHtml = SharedTemplates.getTopNav("", "sitemap");

            List<Map<String, String>> breadcrumbItems = new ArrayList<>();
            breadcrumbItems.add(Map.of("name", "Home", "link", "index.html"));
            breadcrumbItems.add(Map.of("name", "Sitemap", "link", ""));
            data.put("breadcrumbHtml", SharedTemplates.getBreadcrumb(breadcrumbItems));

            String footerHtml = SharedTemplates.getFooter("");

            List<Map<String, String>> bcItems = new ArrayList<>();
            bcItems.add(Map.of("name", "Home", "link", BASE_URL + "/index.html"));
            bcItems.add(Map.of("name", "Sitemap", "link", BASE_URL + "/sitemap.html"));

            String jsonLd = "<script type=\"application/ld+json\">\n" +
                    "{\n" +
                    "  \"@context\": \"https://schema.org\",\n" +
                    "  \"@graph\": [\n" +
                    "    " + SharedTemplates.getBreadcrumbJsonLd(bcItems, BASE_URL + "/sitemap.html#breadcrumb") + ",\n" +
                    "    {\n" +
                    "      \"@type\": \"WebPage\",\n" +
                    "      \"@id\": \"" + BASE_URL + "/sitemap.html\",\n" +
                    "      \"url\": \"" + BASE_URL + "/sitemap.html\",\n" +
                    "      \"name\": \"" + title + "\",\n" +
                    "      \"description\": \"" + description + "\",\n" +
                    "      \"publisher\": { \"@type\": \"Person\", \"name\": \"Mauli Maulmann\" }\n" +
                    "    }\n" +
                    "  ]\n" +
                    "}\n" +
                    "</script>";

            data.put("headHtml", headHtml);
            data.put("jsonLd", jsonLd);
            data.put("topNavHtml", topNavHtml);
            data.put("footerHtml", footerHtml);

            data.put("coreLinks", coreLinks);

            List<Map<String, Object>> cardSeasons = new ArrayList<>();
            for (Map.Entry<String, List<Map<String, String>>> entry : seasonGroups.entrySet()) {
                Map<String, Object> seasonMap = new HashMap<>();
                seasonMap.put("name", "Season " + entry.getKey());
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
