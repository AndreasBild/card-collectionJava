package de.maulmann.seo;


import de.maulmann.core.CardUtils;
import de.maulmann.core.TimestampTracker;
import de.maulmann.model.CardData;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Generates the crawler / AI discovery artifacts written next to the sitemaps: {@code robots.txt},
 * {@code llms.txt}, {@code llms-full.txt} and the {@code rss.xml} feed.
 *
 * <p>Extracted from {@code SitemapGenerator} (which had grown past 1,200 lines) without changing any
 * generated output.
 */
final class SiteDiscoveryFiles {

    private static final Logger log = LoggerFactory.getLogger(SiteDiscoveryFiles.class);
    private static final String BASE_URL = CardUtils.BASE_URL;
    private static final String OUTPUT_DIR = "output";
    private static final DateTimeFormatter TRACKER_TIMESTAMP = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");

    private SiteDiscoveryFiles() {}

    static void generateLlmsTxt() {
        generateLlmsTxt(null);
    }

    static void generateLlmsTxt(List<CardData> inMemoryCards) {
        log.info("Generating llms.txt standard index for AI/LLMs...");
        StringBuilder sb = new StringBuilder();
        sb.append("# maulmann.de - Private Sports Card Collection\n\n");
        sb.append("> Authority database and high-resolution visual archive of the Andreas Maulmann Private Collection, specializing in Juwan Howard (1994–present), 90s basketball insert grails, 1/1 Masterpieces, and certified memorabilia.\n\n");

        if (inMemoryCards != null && !inMemoryCards.isEmpty()) {
            int total = inMemoryCards.size();
            long count1of1 = 0;
            long countUltraSp = 0;
            long countSerialized = 0;
            long countAutos = 0;
            long countMem = 0;
            long countRookies = 0;
            long countGemMint = 0;
            long countPackOdds = 0;
            Set<String> seasons = new HashSet<>();

            for (CardData c : inMemoryCards) {
                String season = c.get("Season");
                if (CardUtils.isValidForDisplay(season)) seasons.add(season);

                String printRunStr = c.get("Print Run");
                String serialStr = c.get("Serial");
                String variant = c.get("Variant").toLowerCase();
                String theme = c.get("Theme").toLowerCase();

                int pr = 0;
                if (CardUtils.isValidForDisplay(printRunStr)) {
                    try { pr = Integer.parseInt(printRunStr); } catch (NumberFormatException ex) { log.debug("Non-numeric print run '{}' treated as 0", printRunStr); }
                }

                boolean is1of1 = pr == 1 || "1/1".equalsIgnoreCase(serialStr) || variant.contains("1/1") || variant.contains("masterpiece");
                boolean isPlateOrProof = variant.contains("plate") || variant.contains("proof") || theme.contains("plate") || theme.contains("proof");
                if (is1of1 && !isPlateOrProof) {
                    count1of1++;
                }

                if (pr > 0 && pr <= 10) {
                    countUltraSp++;
                }
                if ((pr > 0 && pr <= 100) || (CardUtils.isValidForDisplay(serialStr) && !serialStr.equals("0"))) {
                    countSerialized++;
                }

                if ("Yes".equalsIgnoreCase(c.get("Autograph")) || variant.contains("auto")) {
                    countAutos++;
                }
                if ("Yes".equalsIgnoreCase(c.get("Memorabilia")) || variant.contains("jersey") || variant.contains("patch")) {
                    countMem++;
                }
                if ("Yes".equalsIgnoreCase(c.get("Rookie"))) {
                    countRookies++;
                }
                if (c.has("Pack Odds")) {
                    countPackOdds++;
                }

                String grade = c.get("Grade");
                String gradingCo = c.get("Grading Co.");
                if (("PSA".equalsIgnoreCase(gradingCo) && "10".equals(grade)) ||
                    ("BGS".equalsIgnoreCase(gradingCo) && ("9.5".equals(grade) || "10".equals(grade))) ||
                    ("SGC".equalsIgnoreCase(gradingCo) && "10".equals(grade))) {
                    countGemMint++;
                }
            }

            sb.append("## Collection Statistics & Highlights\n");
            sb.append("- Total Unique Cards: ").append(String.format("%,d", total)).append(" indexed cards\n");
            sb.append("- Spanning Seasons: ").append(seasons.size()).append(" seasons (1994-95 to present)\n");
            sb.append("- 1/1 Masterpieces & Grails: ").append(count1of1).append(" true 1/1 cards\n");
            sb.append("- Ultra Short Prints (≤ 10): ").append(countUltraSp).append(" cards\n");
            sb.append("- Low-Numbered Serialized (≤ 100): ").append(countSerialized).append(" cards\n");
            sb.append("- Certified Autographs: ").append(countAutos).append(" cards\n");
            sb.append("- Game-Used Patches & Memorabilia: ").append(countMem).append(" cards\n");
            sb.append("- Official Rookie Cards (RC): ").append(countRookies).append(" cards\n");
            sb.append("- Gem Mint Graded (PSA 10 / BGS 9.5): ").append(countGemMint).append(" cards\n");
            if (countPackOdds > 0) {
                sb.append("- Documented Pack Odds / Tough Pulls: ").append(countPackOdds).append(" cards with factory insertion ratios\n");
            }
            sb.append("\n");
        } else {
            sb.append("## Collection Statistics\n");
            sb.append("- Total Unique Cards: 1,440+ cards\n");
            sb.append("- Subject: Juwan Howard (Michigan Fab Five, Washington Bullets/Wizards, Miami Heat)\n\n");
        }

        sb.append("## Core Vault Pages & Interactive Tools\n");
        sb.append("- [Juwan Howard Master Collection](").append(BASE_URL).append("/Juwan-Howard-Collection.html): Complete searchable vault of Juwan Howard trading cards with filters for PMGs, Rubies, Autographs, and Rookies.\n");
        sb.append("- [3D 9-Pocket Collector Binder](").append(BASE_URL).append("/binder.html): Interactive virtual 9-pocket trading card binder with 3D page flips and card inspection.\n");
        sb.append("- [Parallel Rainbow Tracker](").append(BASE_URL).append("/rainbows.html): Visual tracking system for completing parallel rainbows (Base, Refractor, Atomic, PMG, 1/1 Masterpiece).\n");
        sb.append("- [Flawless Collection](").append(BASE_URL).append("/Flawless.html): 2008 Upper Deck Exquisite Flawless basketball collection featuring rare on-card autographs of Michael Jordan, Bill Russell, Kobe Bryant, and LeBron James.\n");
        sb.append("- [Panini Rarities](").append(BASE_URL).append("/Panini.html): Debut 2012-13 Panini Flawless basketball collection featuring ruby parallels (/15), emeralds (/5), and on-card autographs of NBA legends.\n");
        sb.append("- [Baseball Showcase](").append(BASE_URL).append("/Baseball.html): Curated gallery of 2005 Upper Deck Ultimate Signature Edition baseball cards, featuring 'Immortal Inscriptions' and rare autographs.\n");
        sb.append("- [Wantlist](").append(BASE_URL).append("/Wantlist.html): Actively sought-after holy grails and missing rainbow pieces.\n\n");

        sb.append("## Machine-Readable Endpoints & AI Feeds\n");
        sb.append("- [llms-full.txt](").append(BASE_URL).append("/llms-full.txt): Complete detailed text database of all cards, image URLs, and entity metadata for LLM ingestion.\n");
        sb.append("- [sitemap.xml](").append(BASE_URL).append("/sitemap.xml): Comprehensive XML sitemap index referencing all 35+ sub-sitemaps and 5,900+ high-res card scans.\n");
        sb.append("- [rss.xml](").append(BASE_URL).append("/rss.xml): RSS 2.0 discovery feed highlighting recent card additions and holy grail acquisitions.\n");
        sb.append("- [latest.json](").append(BASE_URL).append("/latest.json): Machine-readable JSON summary for offline PWA sync.\n");

        Path llmsPath = Paths.get(OUTPUT_DIR, "llms.txt");
        try {
            Files.writeString(llmsPath, sb.toString(), StandardCharsets.UTF_8);
            log.info("llms.txt successfully generated!");
        } catch (IOException e) {
            log.error("Failed to write llms.txt: {}", e.getMessage());
        }
    }

    static void generateLlmsFullTxt(List<CardData> inMemoryCards) {
        log.info("Generating llms-full.txt for AI/LLM RAG Indexing...");
        StringBuilder sb = new StringBuilder();
        sb.append("# maulmann.de - Full Private Collection Knowledge Base for LLMs\n\n");
        sb.append("> Comprehensive dataset index and authority reference for the Andreas Maulmann Private Trading Card Collection.\n");
        sb.append("> Featuring extensive collections of Juwan Howard (1994–present), Flawless High-End Sets, Panini Rarities, and Baseball Grails.\n");
        sb.append("> Web: ").append(BASE_URL).append("/\n\n");

        sb.append("## Collector & Subject Profile: Juwan Howard\n");
        sb.append("- Background: Key member of the iconic Michigan 'Fab Five' (1991–1994), #5 Overall Pick in the 1994 NBA Draft by Washington Bullets.\n");
        sb.append("- Accolades: NBA All-Star (1996), All-NBA Third Team (1996), NBA All-Rookie First Team (1995), 2x NBA Champion (Miami Heat 2012, 2013).\n");
        sb.append("- Collection Scope: 1,440+ unique Juwan Howard trading cards spanning 1994 to present, including 1/1 Masterpieces, Superfractors, Precious Metal Gems (PMGs), Rubies, Platinum Medallions, and multi-piece game-worn patches.\n\n");

        sb.append("## Hobby Taxonomy & Parallel Tiers\n");
        sb.append("- Tier 1 (Ultra-Rare Grails): 1-of-1 Masterpieces, Superfractors, PMG Precious Metal Gems, Emeralds, Rubies (#/50 or less).\n");
        sb.append("- Tier 2 (High-End Numbered): Refractors, Atomic Refractors, Die-Cut Parallels, Credentials, Legacy Collection (#/100 or less).\n");
        sb.append("- Tier 3 (Certified Memorabilia & Autographs): On-Card Signatures, Game-Used Jersey Patches, Prime Tag Relics.\n");
        sb.append("- Tier 4 (Graded Condition Standards): PSA 10 Gem Mint, BGS 9.5 True Gem, SGC 10 Pristine specimens.\n\n");

        sb.append("## Core Overview & Feature Pages\n");
        sb.append("- Home & Hub: ").append(BASE_URL).append("/\n");
        sb.append("- Juwan Howard Master Collection: ").append(BASE_URL).append("/Juwan-Howard-Collection.html\n");
        sb.append("- 3D 9-Pocket Collector's Binder: ").append(BASE_URL).append("/binder.html\n");
        sb.append("- Parallel Rainbow Tracker: ").append(BASE_URL).append("/rainbows.html\n");
        sb.append("- Flawless Collection: ").append(BASE_URL).append("/Flawless.html\n");
        sb.append("- Panini Rarities: ").append(BASE_URL).append("/Panini.html\n");
        sb.append("- Baseball Collection: ").append(BASE_URL).append("/Baseball.html\n");
        sb.append("- Most Wanted Cards (Wantlist): ").append(BASE_URL).append("/Wantlist.html\n\n");

        sb.append("## Complete Card Index & Direct URLs\n\n");

        if (inMemoryCards != null && !inMemoryCards.isEmpty()) {
            for (CardData c : inMemoryCards) {
                String loc = BASE_URL + "/" + c.fullRelativePath;
                String title = CardMetadataRenderer.generateH1(c);
                String desc = CardMetadataRenderer.generateMetaDescription(c);

                sb.append("### ").append(title).append("\n");
                sb.append("- URL: ").append(loc).append("\n");
                if (!desc.isEmpty()) {
                    sb.append("- Description: ").append(desc).append("\n");
                }

                String player = c.get("Player");
                String season = c.get("Season");
                String company = c.get("Company");
                if (company.isEmpty()) company = c.get("Manufacturer");
                String brand = c.get("Brand");
                String variant = c.get("Variant");
                String number = c.get("Card Number");
                if (number.isEmpty()) number = c.get("Number");
                String printRun = c.get("Print Run");
                if (printRun.isEmpty()) printRun = c.get("Serial/Print Run");
                if (printRun.isEmpty()) printRun = c.get("Serial");
                String grading = c.get("Grading Co.");
                if (!grading.isEmpty()) {
                    String gVal = c.get("Grade");
                    if (!gVal.isEmpty()) grading += " " + gVal;
                } else {
                    grading = c.get("Grading");
                }

                List<String> specs = new ArrayList<>();
                if (!player.isEmpty()) specs.add("Player: " + player);
                if (!season.isEmpty()) specs.add("Season: " + season);
                if (!company.isEmpty()) specs.add("Company: " + company);
                if (!brand.isEmpty()) specs.add("Brand: " + brand);
                if (!variant.isEmpty() && !variant.equalsIgnoreCase("Base")) specs.add("Variant: " + variant);
                if (!number.isEmpty()) specs.add("Card #: " + number);
                if (!printRun.isEmpty() && !printRun.equals("-")) specs.add("Serial: " + printRun);
                if (c.has("Pack Odds")) specs.add("Pack Odds: " + c.get("Pack Odds"));
                if (!grading.isEmpty() && !grading.equals("-")) specs.add("Grading: " + grading);

                if (c.estimatedValue != null && c.estimatedValue > 0) {
                    specs.add("Est. Market Value: $" + String.format(Locale.US, "%.2f", c.estimatedValue));
                }
                if (c.lastSoldPrice != null && c.lastSoldPrice > 0) {
                    String compStr = "Last Comp: $" + String.format(Locale.US, "%.2f", c.lastSoldPrice);
                    if (c.lastSoldDate != null && !c.lastSoldDate.isBlank()) {
                        compStr += " (" + c.lastSoldDate + ")";
                    }
                    specs.add(compStr);
                }
                if (c.popTotal != null && c.popTotal > 0) {
                    specs.add("PSA Pop: " + c.popTotal + (c.popHigher != null ? " (Higher: " + c.popHigher + ")" : ""));
                }

                if (!specs.isEmpty()) {
                    sb.append("- Attributes: ").append(String.join(" | ", specs)).append("\n");
                }
                sb.append("\n");
            }
        } else {
            Path outputDirPath = Paths.get(OUTPUT_DIR);
            List<Path> allPaths = new ArrayList<>();
            if (Files.exists(outputDirPath)) {
                try (Stream<Path> paths = Files.walk(outputDirPath)) {
                    paths.filter(Files::isRegularFile)
                            .filter(p -> p.toString().endsWith(".html"))
                            .forEach(allPaths::add);
                } catch (IOException ex) {
                    log.warn("Could not scan {} for llms-full fallback: {}", outputDirPath, ex.getMessage());
                }
            }
            for (Path path : allPaths) {
                String relativePath = outputDirPath.relativize(path).toString().replace("\\", "/");
                if (!relativePath.startsWith("cards/")) continue;

                String fileName = path.getFileName().toString().replace(".html", "");
                String loc = BASE_URL + "/" + relativePath;

                try {
                    Document doc = Jsoup.parse(path.toFile(), "UTF-8");
                    String title = doc.select("h1").text();
                    String desc = doc.select("meta[name=description]").attr("content");
                    if (title.isEmpty()) title = fileName;

                    sb.append("### ").append(title).append("\n");
                    sb.append("- URL: ").append(loc).append("\n");
                    if (!desc.isEmpty()) {
                        sb.append("- Description: ").append(desc).append("\n");
                    }

                    String player = HtmlSpecs.getSpecValue(doc, "Player");
                    String season = HtmlSpecs.getSpecValue(doc, "Season");
                    String company = HtmlSpecs.getSpecValue(doc, "Company");
                    if (company.isEmpty()) company = HtmlSpecs.getSpecValue(doc, "Manufacturer");
                    String brand = HtmlSpecs.getSpecValue(doc, "Brand");
                    String variant = HtmlSpecs.getSpecValue(doc, "Variant");
                    String number = HtmlSpecs.getSpecValue(doc, "Card Number");
                    if (number.isEmpty()) number = HtmlSpecs.getSpecValue(doc, "Number");
                    String printRun = HtmlSpecs.getSpecValue(doc, "Print Run");
                    if (printRun.isEmpty()) printRun = HtmlSpecs.getSpecValue(doc, "Serial/Print Run");
                    if (printRun.isEmpty()) printRun = HtmlSpecs.getSpecValue(doc, "Serial");
                    String grading = HtmlSpecs.getSpecValue(doc, "Grading Co.");
                    if (!grading.isEmpty()) {
                        String gVal = HtmlSpecs.getSpecValue(doc, "Grade");
                        if (!gVal.isEmpty()) grading += " " + gVal;
                    } else {
                        grading = HtmlSpecs.getSpecValue(doc, "Grading");
                    }

                    List<String> specs = new ArrayList<>();
                    if (!player.isEmpty()) specs.add("Player: " + player);
                    if (!season.isEmpty()) specs.add("Season: " + season);
                    if (!company.isEmpty()) specs.add("Company: " + company);
                    if (!brand.isEmpty()) specs.add("Brand: " + brand);
                    if (!variant.isEmpty() && !variant.equalsIgnoreCase("Base")) specs.add("Variant: " + variant);
                    if (!number.isEmpty()) specs.add("Card #: " + number);
                    if (!printRun.isEmpty() && !printRun.equals("-")) specs.add("Serial: " + printRun);
                    if (!grading.isEmpty() && !grading.equals("-")) specs.add("Grading: " + grading);

                    if (!specs.isEmpty()) {
                        sb.append("- Attributes: ").append(String.join(" | ", specs)).append("\n");
                    }
                    sb.append("\n");
                } catch (Exception ex) {
                    log.debug("Could not build detailed llms-full entry for {}: {}", fileName, ex.getMessage());
                    sb.append("- ").append(fileName).append(": ").append(loc).append("\n");
                }
            }
        }

        Path llmsFullPath = Paths.get(OUTPUT_DIR, "llms-full.txt");
        try {
            Files.writeString(llmsFullPath, sb.toString(), StandardCharsets.UTF_8);
            log.info("llms-full.txt successfully generated!");
        } catch (IOException e) {
            log.error("Failed to write llms-full.txt: {}", e.getMessage());
        }
    }

    static void generateRssFeed(List<CardData> inMemoryCards, TimestampTracker timestampTracker) {
        log.info("Generating RSS feed (rss.xml)...");
        StringBuilder rss = new StringBuilder();
        rss.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        rss.append("<rss version=\"2.0\" xmlns:atom=\"http://www.w3.org/2005/Atom\">\n");
        rss.append("  <channel>\n");
        rss.append("    <title>Maulmann Trading Cards - Private Collection Updates</title>\n");
        rss.append("    <link>").append(BASE_URL).append("/</link>\n");
        rss.append("    <description>Latest additions and rare card highlights from the Maulmann Private Card Vault.</description>\n");
        rss.append("    <language>en-us</language>\n");
        rss.append("    <atom:link href=\"").append(BASE_URL).append("/rss.xml\" rel=\"self\" type=\"application/rss+xml\" />\n");

        String channelPubDate;
        if (timestampTracker != null) {
            String stableTime = timestampTracker.getStableTimestamp("rss.xml", "RSS_FEED_STATIC_MARKER");
            try {
                LocalDateTime ldt = LocalDateTime.parse(stableTime, TRACKER_TIMESTAMP);
                channelPubDate = SitemapGenerator.RFC_822.format(ldt.toInstant(ZoneOffset.UTC));
            } catch (Exception e) {
                channelPubDate = SitemapGenerator.RFC_822.format(Instant.now());
            }
        } else {
            channelPubDate = SitemapGenerator.RFC_822.format(Instant.now());
        }

        rss.append("    <pubDate>").append(channelPubDate).append("</pubDate>\n");

        int itemCap = 50;
        int addedCount = 0;

        if (inMemoryCards != null && !inMemoryCards.isEmpty()) {
            for (CardData c : inMemoryCards) {
                String relativePath = c.fullRelativePath;
                String loc = BASE_URL + "/" + relativePath;
                String title = CardMetadataRenderer.generateH1(c);
                String desc = CardMetadataRenderer.generateMetaDescription(c);

                String pubDate;
                if (timestampTracker != null) {
                    String isoDate = timestampTracker.getIsoDate(relativePath);
                    try {
                        pubDate = SitemapGenerator.isoDateToRfc822(isoDate);
                    } catch (Exception e) {
                        pubDate = channelPubDate;
                    }
                } else {
                    pubDate = channelPubDate;
                }

                rss.append("    <item>\n");
                rss.append("      <title>").append(escapeXml(title)).append("</title>\n");
                rss.append("      <link>").append(escapeXml(loc)).append("</link>\n");
                rss.append("      <guid isPermaLink=\"true\">").append(escapeXml(loc)).append("</guid>\n");
                rss.append("      <pubDate>").append(pubDate).append("</pubDate>\n");
                if (!desc.isEmpty()) {
                    rss.append("      <description>").append(escapeXml(desc)).append("</description>\n");
                }
                rss.append("    </item>\n");

                addedCount++;
                if (addedCount >= itemCap) break;
            }
        } else {
            Path outputDirPath = Paths.get(OUTPUT_DIR);
            List<Path> allPaths = new ArrayList<>();
            if (Files.exists(outputDirPath)) {
                try (Stream<Path> paths = Files.walk(outputDirPath)) {
                    paths.filter(Files::isRegularFile)
                            .filter(p -> p.toString().endsWith(".html"))
                            .forEach(allPaths::add);
                } catch (IOException ex) {
                    log.warn("Could not scan {} for RSS fallback: {}", outputDirPath, ex.getMessage());
                }
            }

            for (Path path : allPaths) {
                String relativePath = outputDirPath.relativize(path).toString().replace("\\", "/");
                if (!relativePath.startsWith("cards/")) continue;

                String loc = BASE_URL + "/" + relativePath;

                try {
                    Document doc = Jsoup.parse(path.toFile(), "UTF-8");
                    String title = doc.select("h1").text();
                    String desc = doc.select("meta[name=description]").attr("content");
                    if (title.isEmpty()) title = path.getFileName().toString().replace(".html", "");

                    String pubDate;
                    if (timestampTracker != null) {
                        String isoDate = timestampTracker.getIsoDate(relativePath);
                        try {
                            pubDate = SitemapGenerator.isoDateToRfc822(isoDate);
                        } catch (Exception e) {
                            pubDate = channelPubDate;
                        }
                    } else {
                        pubDate = channelPubDate;
                    }

                    rss.append("    <item>\n");
                    rss.append("      <title>").append(escapeXml(title)).append("</title>\n");
                    rss.append("      <link>").append(escapeXml(loc)).append("</link>\n");
                    rss.append("      <guid isPermaLink=\"true\">").append(escapeXml(loc)).append("</guid>\n");
                    rss.append("      <pubDate>").append(pubDate).append("</pubDate>\n");
                    if (!desc.isEmpty()) {
                        rss.append("      <description>").append(escapeXml(desc)).append("</description>\n");
                    }
                    rss.append("    </item>\n");

                    addedCount++;
                    if (addedCount >= itemCap) break;
                } catch (Exception ex) {
                    log.warn("Skipping RSS item due to error: {}", ex.getMessage());
                }
            }
        }

        rss.append("  </channel>\n");
        rss.append("</rss>");

        Path rssPath = Paths.get(OUTPUT_DIR, "rss.xml");
        try {
            Files.writeString(rssPath, rss.toString(), StandardCharsets.UTF_8);
            log.info("rss.xml successfully generated! ({} items)", addedCount);
        } catch (IOException e) {
            log.error("Failed to write rss.xml: {}", e.getMessage());
        }
    }

    static void generateRobotsTxt() throws IOException {
        StringBuilder robots = new StringBuilder();

        robots.append("User-agent: *\n");
        robots.append("Allow: /\n\n");

        robots.append("User-agent: Googlebot-Image\n");
        robots.append("Allow: /images/\n\n");

        robots.append("User-agent: GPTBot\nAllow: /\n\n");
        robots.append("User-agent: ChatGPT-User\nAllow: /\n\n");
        robots.append("User-agent: ClaudeBot\nAllow: /\n\n");
        robots.append("User-agent: Claude-Web\nAllow: /\n\n");
        robots.append("User-agent: PerplexityBot\nAllow: /\n\n");
        robots.append("User-agent: Google-Extended\nAllow: /\n\n");
        robots.append("User-agent: Applebot\nAllow: /\n\n");
        robots.append("User-agent: Meta-ExternalAgent\nAllow: /\n\n");
        robots.append("User-agent: Amazonbot\nAllow: /\n\n");
        robots.append("User-agent: ByteDance\nAllow: /\n\n");
        robots.append("User-agent: OAI-SearchBot\nAllow: /\n\n");
        robots.append("User-agent: CCBot\nAllow: /\n\n");

        robots.append("Sitemap: ").append(BASE_URL).append("/sitemap.xml\n\n");
        robots.append("# LLM Manifests (Markdown / Plaintext index for AI Agents)\n");
        robots.append("# ").append(BASE_URL).append("/llms.txt\n");
        robots.append("# ").append(BASE_URL).append("/llms-full.txt\n");

        Path robotsPath = Paths.get(OUTPUT_DIR, "robots.txt");
        Files.writeString(robotsPath, robots.toString(), StandardCharsets.UTF_8);
    }

    private static String escapeXml(String text) {
        return CardUtils.escapeXml(text);
    }
}
