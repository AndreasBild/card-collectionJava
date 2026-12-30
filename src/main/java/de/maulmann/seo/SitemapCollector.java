package de.maulmann.seo;


import de.maulmann.core.CardUtils;
import de.maulmann.core.TimestampTracker;
import de.maulmann.core.UrlRedirects;
import de.maulmann.media.CardImageResolver;
import de.maulmann.model.CardData;
import de.maulmann.seo.SitemapGenerator.ImageEntry;
import de.maulmann.seo.SitemapGenerator.SitemapUrlEntry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gathers everything the sitemap files need from one generation run: the per-sitemap URL entries (main,
 * highlights, per card group), the HTML-sitemap link lists and the image count.
 *
 * <p>Extracted from the former 330-line {@code SitemapGenerator.generate} so that each source (core pages,
 * in-memory cards, cards scanned from disk) is one small method. The per-page logic is moved verbatim: entry
 * order, change frequencies, priorities and image selection decide the bytes of every sitemap and must not drift.
 *
 * <p>Instances are single-use and not thread-safe: one is created per {@code generate} call.
 */
final class SitemapCollector {

    private static final Logger log = LoggerFactory.getLogger(SitemapCollector.class);
    private static final String BASE_URL = CardUtils.BASE_URL;
    private static final Set<String> EXCLUDED_CORE_PAGES = Set.of("error.html", "offline.html");
    private static final Set<String> AGGREGATE_SHOWCASE_PAGES = Set.of("binder.html", "rainbows.html");
    private static final int MAX_CORE_IMAGES_PER_URL = 100;

    private final Path outputDirPath;
    private final String todayIso;

    private final AtomicInteger imagesAdded = new AtomicInteger(0);
    private final List<Map<String, String>> coreLinks = new ArrayList<>();
    private final Map<String, List<Map<String, String>>> seasonGroups = new TreeMap<>();
    private final List<SitemapUrlEntry> mainEntries = new ArrayList<>();
    private final List<SitemapUrlEntry> highlightEntries = new ArrayList<>();
    private final Map<String, List<SitemapUrlEntry>> cardGroupEntries = new TreeMap<>();

    SitemapCollector(Path outputDirPath, String todayIso) {
        this.outputDirPath = outputDirPath;
        this.todayIso = todayIso;
    }

    List<Map<String, String>> coreLinks() { return coreLinks; }

    Map<String, List<Map<String, String>>> seasonGroups() { return seasonGroups; }

    List<SitemapUrlEntry> mainEntries() { return mainEntries; }

    List<SitemapUrlEntry> highlightEntries() { return highlightEntries; }

    Map<String, List<SitemapUrlEntry>> cardGroupEntries() { return cardGroupEntries; }

    int imagesAdded() { return imagesAdded.get(); }

    /** Last-modified date for a page: the tracker's stable date when present, else the file's mtime. */
    private String lastModFromDisk(Path path, String relativePath) {
        TimestampTracker tracker = SitemapGenerator.currentTimestampTracker();
        if (tracker != null) {
            return tracker.getIsoDate(relativePath);
        }
        try {
            return SitemapGenerator.ISO_DATE.format(Files.getLastModifiedTime(path).toInstant());
        } catch (Exception e) {
            return todayIso;
        }
    }

    private static boolean isDefaultOutputDir(Path dir) {
        return dir != null
                && dir.toAbsolutePath().normalize().equals(Paths.get("output").toAbsolutePath().normalize());
    }

    /**
     * Checks whether a card scan exists under {@code outputDirPath/images/} (or {@code CardImageResolver} for the
     * default {@code output/} directory). Returns {@code true} in isolated temp directories without an {@code images/}
     * folder so synthetic unit tests remain unaffected unless they explicitly materialize {@code images/}.
     */
    private boolean scanExists(String seasonFolder, String resolvedImageBase, String side) {
        if (isDefaultOutputDir(outputDirPath)) {
            return CardImageResolver.hasScanOrUnindexed(seasonFolder, resolvedImageBase, side);
        }
        Path imagesDir = outputDirPath.resolve("images");
        if (!Files.isDirectory(imagesDir)) {
            return true;
        }
        return Files.exists(imagesDir.resolve(seasonFolder).resolve(resolvedImageBase + "-" + side + ".avif"));
    }

    /** Verifies an absolute image URL points to a real file when {@code outputDirPath/images/} exists. */
    private boolean imageUrlExists(String absUrl) {
        if (absUrl == null || !absUrl.startsWith(BASE_URL + "/")) {
            return true;
        }
        Path imagesDir = outputDirPath.resolve("images");
        if (!Files.isDirectory(imagesDir)) {
            return true;
        }
        String relPath = absUrl.substring((BASE_URL + "/").length());
        return Files.exists(outputDirPath.resolve(relPath));
    }

    private static String coreChangeFreq(String relativePath) {
        return switch (relativePath) {
            case "index.html", "Juwan-Howard-Collection.html" -> "daily";
            case "imprint.html", "privacy.html" -> "yearly";
            default -> "weekly";
        };
    }

    private static String corePriority(String relativePath) {
        return switch (relativePath) {
            case "index.html", "Juwan-Howard-Collection.html" -> "1.0";
            case "Flawless.html", "Panini.html", "Baseball.html", "Wantlist.html", "rainbows.html", "binder.html" -> "0.9";
            case "sitemap.html" -> "0.8";
            case "imprint.html", "privacy.html" -> "0.3";
            default -> "0.7";
        };
    }

    /** Core HTML pages in the output root (always read from disk, about ten files). */
    void collectCorePages() throws IOException {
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
            if (EXCLUDED_CORE_PAGES.contains(relativePath)) {
                continue;
            }
            String loc = BASE_URL + "/" + relativePath;
            if (loc.endsWith("/index.html")) {
                loc = loc.replace("/index.html", "/");
            }

            String lastModDate = lastModFromDisk(path, relativePath);

            List<ImageEntry> images = new ArrayList<>();
            try {
                Document doc = Jsoup.parse(path.toFile(), "UTF-8");
                String pageTitle = pageTitle(doc, relativePath);

                Map<String, String> linkMap = new HashMap<>();
                linkMap.put("url", relativePath);
                linkMap.put("text", pageTitle);
                coreLinks.add(linkMap);

                // Extract core page images (skip aggregate showcase pages whose cards are already indexed canonically)
                if (!AGGREGATE_SHOWCASE_PAGES.contains(relativePath)) {
                    Set<String> processedImageUrls = new HashSet<>();
                    for (Element img : doc.select("img")) {
                        if (images.size() >= MAX_CORE_IMAGES_PER_URL) {
                            break;
                        }
                        String imgAlt = img.attr("alt").trim();
                        if (imgAlt.isEmpty() && !img.parents().select("[aria-hidden=true]").isEmpty()) {
                            continue;
                        }
                        if (imgAlt.isEmpty() && img.closest("[aria-hidden=true]") != null) {
                            continue;
                        }
                        String src = img.attr("src");
                        if (src.isEmpty() || src.startsWith("data:")) continue;
                        String absLoc = SitemapImageResolver.resolveImageLoc(relativePath, src);
                        String highRes = SitemapImageResolver.toHighResLoc(absLoc);
                        if (!highRes.isEmpty() && imageUrlExists(highRes) && processedImageUrls.add(highRes)) {
                            String imgTitle = img.attr("title").trim();
                            String finalTitle = !imgTitle.isEmpty() ? imgTitle : (!imgAlt.isEmpty() ? imgAlt : pageTitle);
                            String finalCaption = !imgAlt.isEmpty() ? imgAlt : finalTitle;
                            images.add(new ImageEntry(highRes, finalTitle, finalCaption));
                            imagesAdded.incrementAndGet();
                        }
                    }
                }
            } catch (IOException e) {
                log.error("Could not parse core page {}: {}", path, e.getMessage());
            }

            mainEntries.add(new SitemapUrlEntry(
                    relativePath, loc, lastModDate, coreChangeFreq(relativePath), corePriority(relativePath), images));
        }
    }

    /** Title without the " | site" suffix; falls back to the relative path for untitled pages. */
    private static String pageTitle(Document doc, String relativePath) {
        String pageTitle = doc.title();
        if (pageTitle.contains("|")) {
            pageTitle = pageTitle.split("\\|")[0].trim();
        }
        if (pageTitle.isEmpty()) pageTitle = relativePath;
        return pageTitle;
    }

    /** One card from the in-memory dataset (the normal path during a full build). */
    void collectCard(CardData c) {
        String relativePath = c.fullRelativePath;
        String loc = BASE_URL + "/" + relativePath;

        TimestampTracker tracker = SitemapGenerator.currentTimestampTracker();
        String lastModDate = tracker != null ? tracker.getIsoDate(relativePath) : todayIso;

        String h1Title = CardMetadataRenderer.generateH1(c);
        String rawImageBase = c.filenameBase.contains("-") ? c.filenameBase.substring(0, c.filenameBase.lastIndexOf("-")) : c.filenameBase;
        String resolvedImageBase = CardImageResolver.resolveDiskImageBase(c.seasonFolder, rawImageBase, c);

        String frontImgUrl = BASE_URL + "/images/" + c.seasonFolder + "/" + resolvedImageBase + "-front.avif";
        String backImgUrl = BASE_URL + "/images/" + c.seasonFolder + "/" + resolvedImageBase + "-back.avif";

        List<ImageEntry> images = new ArrayList<>();
        if (scanExists(c.seasonFolder, resolvedImageBase, "front")) {
            images.add(new ImageEntry(
                    frontImgUrl,
                    CardMetadataRenderer.generateAltText(c, "front"),
                    CardMetadataRenderer.generateCaption(c, "front")));
        }
        if (scanExists(c.seasonFolder, resolvedImageBase, "back")) {
            images.add(new ImageEntry(
                    backImgUrl,
                    CardMetadataRenderer.generateAltText(c, "back"),
                    CardMetadataRenderer.generateCaption(c, "back")));
        }
        imagesAdded.addAndGet(images.size());

        // HTML Sitemap link (includes normalized setName for Season -> Set grouping)
        String company = c.get("Company").trim();
        String brand = c.get("Brand").trim();
        String setName;
        if (!company.isEmpty() && !brand.isEmpty()) {
            setName = brand.toLowerCase().startsWith(company.toLowerCase()) ? brand : company + " " + brand;
        } else if (!brand.isEmpty()) {
            setName = brand;
        } else if (!company.isEmpty()) {
            setName = company;
        } else {
            setName = "Other Sets";
        }
        Map<String, String> linkMap = new HashMap<>();
        linkMap.put("url", relativePath);
        linkMap.put("player", c.get("Player"));
        linkMap.put("company", c.get("Company"));
        linkMap.put("brand", c.get("Brand"));
        linkMap.put("theme", c.get("Theme"));
        linkMap.put("variant", c.get("Variant"));
        linkMap.put("number", c.get("Number"));
        linkMap.put("setName", setName);
        linkMap.put("text", h1Title);
        seasonGroups.computeIfAbsent(c.seasonFolder, k -> new ArrayList<>()).add(linkMap);

        addCardEntry(SitemapGenerator.isHighlightCard(c), c.seasonFolder, relativePath, loc, lastModDate, images);
    }

    /** Files a card into the highlights sitemap or its group's sitemap, with the matching freq/priority. */
    private void addCardEntry(boolean highlight, String groupName, String relativePath, String loc, String lastModDate, List<ImageEntry> images) {
        if (highlight) {
            highlightEntries.add(new SitemapUrlEntry(relativePath, loc, lastModDate, "weekly", "0.9", images));
        } else {
            cardGroupEntries.computeIfAbsent(groupName, k -> new ArrayList<>())
                    .add(new SitemapUrlEntry(relativePath, loc, lastModDate, "yearly", "0.5", images));
        }
    }

    /** Fallback when no in-memory dataset is available: scan the generated card pages under output/cards. */
    void collectCardsFromDisk() throws IOException {
        List<Path> allPaths = new ArrayList<>();
        if (Files.exists(outputDirPath)) {
            try (Stream<Path> paths = Files.walk(outputDirPath)) {
                paths.filter(Files::isRegularFile)
                        .filter(p -> p.toString().endsWith(".html"))
                        .forEach(allPaths::add);
            }
        }

        Map<String, String> redirects = UrlRedirects.load();
        for (Path path : allPaths) {
            String relativePath = outputDirPath.relativize(path).toString().replace("\\", "/");
            if (!relativePath.startsWith("cards/")) continue;
            if (redirects.containsKey(relativePath)) continue;
            String loc = BASE_URL + "/" + relativePath;
            String lastModDate = lastModFromDisk(path, relativePath);

            List<ImageEntry> images = new ArrayList<>();
            Document doc = null;
            try {
                doc = Jsoup.parse(path.toFile(), "UTF-8");
                String pageTitle = pageTitle(doc, relativePath);
                addDiskCardLink(doc, relativePath, pageTitle);
                Set<String> processedImageUrls = new HashSet<>();
                collectPictureImages(doc, relativePath, pageTitle, processedImageUrls, images);
                collectStandaloneImages(doc, relativePath, pageTitle, processedImageUrls, images);
            } catch (IOException e) {
                log.error("Could not parse {}: {}", path, e.getMessage());
            }

            addCardEntry(SitemapGenerator.isHighlightCard(doc, relativePath), SitemapGenerator.extractGroupName(relativePath),
                    relativePath, loc, lastModDate, images);
        }
    }

    /** HTML-sitemap link for a card page that was read back from disk. */
    private void addDiskCardLink(Document doc, String relativePath, String pageTitle) {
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
    }

    /** Images inside {@code <picture>} elements, with title/caption taken from the img, figcaption and alt text. */
    private void collectPictureImages(Document doc, String relativePath, String pageTitle, Set<String> processedImageUrls, List<ImageEntry> images) {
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
    }

    /** Fallback for standalone {@code <img>} elements (not inside a {@code <picture>}). */
    private void collectStandaloneImages(Document doc, String relativePath, String pageTitle, Set<String> processedImageUrls, List<ImageEntry> images) {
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
    }
}
