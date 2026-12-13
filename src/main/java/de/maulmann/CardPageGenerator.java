package de.maulmann;

import freemarker.template.Configuration;
import freemarker.template.Template;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * High-performance Card Detail Page generator using Java Virtual Threads and FreeMarker.
 */
public class CardPageGenerator {

    private static final String BASE_FOLDER = "output/cards";
    private static final String RELATIVE_IMAGES_PATH = "../../images";
    private static final String BASE_URL = CardUtils.BASE_URL;
    private static final Logger log = LoggerFactory.getLogger(CardPageGenerator.class);
    public static final String ROOT = "../../";

    private static final List<String> duplicateLog = Collections.synchronizedList(new ArrayList<>());
    private static final TriviaManager triviaManager = TriviaManager.getInstance();
    private static final FirebaseConfigManager firebaseConfigManager = new FirebaseConfigManager();
    private static TimestampTracker timestampTracker;


    public static void setTimestampTracker(TimestampTracker tracker) {
        timestampTracker = tracker;
    }

    private static final Configuration fmConfig = CardUtils.getFreeMarkerConfig();


    // Cache for CardData objects to avoid redundant MD5 hash computation across multiple passes
    private static final ConcurrentHashMap<String, CardData> CARD_DATA_CACHE = new ConcurrentHashMap<>();

    /**
     * Returns a cached CardData for the given CardJson, avoiding redundant attribute mapping and MD5 hashing.
     */
    public static CardData computeCardData(CardJson c) {
        String fingerprint = (c.id() != null ? c.id() : "") + "|" +
                (c.player() != null ? c.player() : "") + "|" +
                (c.season() != null ? c.season() : "") + "|" +
                (c.brand() != null ? c.brand() : "") + "|" +
                (c.variant() != null ? c.variant() : "") + "|" +
                (c.cardNumber() != null ? c.cardNumber() : "") + "|" +
                (c.serialNumber() != null ? c.serialNumber() : "") + "|" +
                (c.gradingCompany() != null ? c.gradingCompany() : "") + "|" +
                (c.grade() != null ? c.grade() : "") + "|" +
                (c.certNumber() != null ? c.certNumber() : "");
        return CARD_DATA_CACHE.computeIfAbsent(fingerprint, k -> new CardData(c, null));
    }



    public static List<CardData> run() {
        return run(true);
    }

    public static List<CardData> run(boolean generateReport) {
        log.info("Starting high-speed Card Page Generation...");
        long startTime = System.currentTimeMillis();
        CardImageResolver.resetExistingImageKeys(); // Refresh image cache
        CardSchemaGenerator.loadRatingCache();
        IndexNowService.ensureValidationFile();
        duplicateLog.clear();
        duplicateLog.add("=== DUPLICATE CARDS LOG ===");
        duplicateLog.add("This file lists all un-numbered cards that were filtered out to prevent duplicate pages.\n");

        Path cardsDir = Paths.get(BASE_FOLDER);
        if (!Files.exists(cardsDir)) {
            try {
                Files.createDirectories(cardsDir);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }

        List<CardData> allProcessedCards = new ArrayList<>();

        List<CardJson> jsonCards = CardDataLoader.loadCardsFromJson("content/json/cards.json");
        if (!jsonCards.isEmpty()) {
            log.info("Generating Juwan Howard card pages from content/json/cards.json ({} cards)...", jsonCards.size());
            List<CardData> juwanCards = new ArrayList<>();
            for (CardJson c : jsonCards) {
                juwanCards.add(new CardData(c, null));
            }
            List<CardData> filteredJuwanCards = filterDuplicateCards(juwanCards, "content/json/cards.json");
            allProcessedCards.addAll(filteredJuwanCards);
            log.info("Deduplication complete: {} cards queued for generation (skipped {} un-numbered duplicates).",
                    filteredJuwanCards.size(), (juwanCards.size() - filteredJuwanCards.size()));
            generateSubPagesMultithreaded(filteredJuwanCards, "Juwan-Howard-Collection.html");
        }

        // Insertion-ordered on purpose: Map.of iterates in an order that is randomised per JVM start, which made
        // Duplicates.txt, llms-full.txt and sitemap-highlights.xml differ between otherwise identical builds
        // (noisy diffs, impossible to verify refactors byte for byte).
        Map<String, String> otherJsonBuckets = new LinkedHashMap<>();
        otherJsonBuckets.put("content/json/baseball.json", "Baseball.html");
        otherJsonBuckets.put("content/json/flawless.json", "Flawless.html");
        otherJsonBuckets.put("content/json/wantlist.json", "Wantlist.html");
        otherJsonBuckets.put("content/json/panini.json", "Panini.html");

        for (Map.Entry<String, String> entry : otherJsonBuckets.entrySet()) {
            String jsonPath = entry.getKey();
            String overviewPage = entry.getValue();

            List<CardJson> cards = CardDataLoader.loadCardsFromJson(jsonPath);
            if (!cards.isEmpty()) {
                log.info("Generating subpages from {} ({} cards)...", jsonPath, cards.size());
                List<CardData> cardDataList = new ArrayList<>();
                for (CardJson c : cards) {
                    cardDataList.add(new CardData(c, null));
                }
                List<CardData> filtered = filterDuplicateCards(cardDataList, jsonPath);
                allProcessedCards.addAll(filtered);
                generateSubPagesMultithreaded(filtered, overviewPage);
            }
        }

        try {
            Path dupPath = Paths.get("output", "Duplicates.txt");
            if (dupPath.getParent() != null) {
                Files.createDirectories(dupPath.getParent());
            }
            Files.write(dupPath, duplicateLog, StandardCharsets.UTF_8);
            log.info("Saved Duplicates.txt with {} entries.", duplicateLog.size() - 4);
        } catch (IOException e) {
            log.error("Failed to write Duplicates.txt", e);
        }

        cleanOrphanedCardFiles(allProcessedCards);
        if (generateReport) {
            generateMissingImagesReport(allProcessedCards);
        }

        long endTime = System.currentTimeMillis();
        log.info("All card pages generated in {} ms.", (endTime - startTime));
        return allProcessedCards;
    }

    private static void cleanOrphanedCardFiles(List<CardData> validCards) {
        Path cardsDir = Paths.get(BASE_FOLDER);
        if (!Files.exists(cardsDir)) return;
        Set<Path> validPaths = validCards.stream()
                .map(c -> Paths.get(BASE_FOLDER, c.seasonFolder, c.filename).toAbsolutePath().normalize())
                .collect(Collectors.toSet());

        try (Stream<Path> stream = Files.walk(cardsDir)) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".html"))
                    .forEach(p -> {
                        if (!validPaths.contains(p.toAbsolutePath().normalize())) {
                            try { Files.deleteIfExists(p); } catch (Exception ex) { log.warn("Could not delete stale page {}: {}", p, ex.getMessage()); }
                        }
                    });
        } catch (Exception e) {
            log.warn("Could not clean orphaned cards: {}", e.getMessage());
        }
    }

    public static void main(String[] args) {
        run();
    }

    private static List<CardData> filterDuplicateCards(List<CardData> rawCards, String sourceName) {
        List<CardData> filteredCards = new ArrayList<>();
        Set<String> seenFingerprints = new HashSet<>();

        duplicateLog.add("\n--- From " + sourceName + " ---");

        for (CardData card : rawCards) {
            String fingerprint = (card.get("Season") + "|" + card.get("Company") + "|" +
                    card.get("Brand") + "|" + card.get("Theme") + "|" +
                    card.get("Variant") + "|" + card.get("Number") + "|" +
                    card.get("Grading Co.") + "|" + card.get("Grade")).toLowerCase();

            String serial = card.get("Serial");
            if (!isValid(serial)) serial = card.get("Serial/Print Run");

            boolean hasSerial = isValid(serial) && !serial.equals("0");

            if (seenFingerprints.contains(fingerprint)) {
                if (!hasSerial) {
                    String dupInfo = card.get("Season") + " " + card.get("Company") + " " +
                            card.get("Brand") + " " + card.get("Theme") + " " +
                            card.get("Variant") + " #" + card.get("Number") + " - " + card.get("Player");
                    duplicateLog.add("[SKIPPED] " + CardUtils.WHITESPACE_RUNS.matcher(dupInfo).replaceAll(" "));
                } else {
                    filteredCards.add(card);
                }
            } else {
                seenFingerprints.add(fingerprint);
                filteredCards.add(card);
            }
        }
        return filteredCards;
    }

    // ------------------------------------------------------------------------------------------------------
    // Public API kept for stability. The implementations live in the focused classes below; these thin
    // delegates mean no caller (SiteBuilderPipeline, BinderPageGenerator, RainbowPageGenerator, tests, ...)
    // had to change when CardPageGenerator was split.
    // ------------------------------------------------------------------------------------------------------

    /** @see CardImageResolver#refreshExistingImageKeys() */
    public static void refreshExistingImageKeys() {
        CardImageResolver.refreshExistingImageKeys();
    }

    /** @see CardImageResolver#resolveDiskImageBase(String, String, CardData) */
    public static String resolveDiskImageBase(String seasonFolder, String imageBaseName, CardData c) {
        return CardImageResolver.resolveDiskImageBase(seasonFolder, imageBaseName, c);
    }

    /** @see CardImageResolver#isImageLandscape(String, String) */
    public static boolean isImageLandscape(String seasonFolder, String imageBaseName) {
        return CardImageResolver.isImageLandscape(seasonFolder, imageBaseName);
    }

    /** @see CardImageResolver#isImageLandscape(String, String, String) */
    public static boolean isImageLandscape(String seasonFolder, String imageBaseName, String side) {
        return CardImageResolver.isImageLandscape(seasonFolder, imageBaseName, side);
    }

    /** @see RelatedCardFinder#findSameBrandCards(CardData, CardIndex, int) */
    public static List<Map<String, String>> findSameBrandCards(CardData currentCard, CardIndex index, int limit) {
        return RelatedCardFinder.findSameBrandCards(currentCard, index, limit);
    }

    /** @see RelatedCardFinder#findSameCompanyCards(CardData, CardIndex, Set, int) */
    public static List<Map<String, String>> findSameCompanyCards(
            CardData currentCard, CardIndex index, Set<String> excludeStableIds, int limit) {
        return RelatedCardFinder.findSameCompanyCards(currentCard, index, excludeStableIds, limit);
    }

    /** @see MissingImagesReport#generate(List) */
    public static void generateMissingImagesReport(List<CardData> cards) {
        MissingImagesReport.generate(cards);
    }

    public static String generateStableId(Map<String, String> attributes) {
        return CardData.generateStableId(attributes);
    }

    private static void generateSubPagesMultithreaded(List<CardData> allCards, String overviewPage) {
        Set<String> rareCardIds = allCards.stream()
                .filter(CardMetadataRenderer::isRareParallel)
                .map(c -> c.stableId)
                .collect(Collectors.toSet());

        CardIndex cardIndex = new CardIndex(allCards);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < allCards.size(); i++) {
                final int index = i;
                final CardData currentCard = allCards.get(index);
                final CardData prevCard = (index > 0) ? allCards.get(index - 1) : null;
                final CardData nextCard = (index < allCards.size() - 1) ? allCards.get(index + 1) : null;

                executor.submit(() -> {
                    try {
                        Path seasonFolder = Paths.get(BASE_FOLDER, currentCard.seasonFolder);
                        if (!Files.exists(seasonFolder)) {
                            Files.createDirectories(seasonFolder);
                        }
                        Path subPagePath = seasonFolder.resolve(currentCard.filename);
                        createSubPage(currentCard, subPagePath, prevCard, nextCard, cardIndex, overviewPage, rareCardIds);
                    } catch (Exception e) {
                        log.error("Failed to generate subpage for card at index " + index, e);
                    }
                });
            }
        }
    }

    private static void createSubPage(CardData c, Path path, CardData prev, CardData next, CardIndex cardIndex, String overviewPage, Set<String> rareCardIds) {
        String h1Title = generateH1(c);
        String browserTitle = generateBrowserTitle(c, overviewPage);
        String metaDesc = generateMetaDescription(c);

        String seasonImgFolder = RELATIVE_IMAGES_PATH + "/" + c.seasonFolder;
        String imageBaseName = c.getRawImageBase();
        String resolvedImageBase = resolveDiskImageBase(c.seasonFolder, imageBaseName, c);

        String frontImgPath = seasonImgFolder + "/" + resolvedImageBase + "-front.avif";
        String backImgPath = seasonImgFolder + "/" + resolvedImageBase + "-back.avif";

        Map<String, Object> data = new HashMap<>();
        data.put("cardId", c.stableId);

        CardSchemaGenerator.CachedRatingData cachedRating = CardSchemaGenerator.getCachedRating(c);
        data.put("initialRatingCount", cachedRating.ratingCount());
        data.put("initialRatingAverage", String.format(Locale.US, "%.1f", cachedRating.average()));
        data.put("initialRatingPercentage", (int) Math.round(cachedRating.percentage()));

        var faqItems = CardSchemaGenerator.computeFaqItems(c);
        String faqHtml = CardSchemaGenerator.generateFaqHtml(faqItems);
        String frontImgUrl = BASE_URL + "/images/" + c.seasonFolder + "/" + resolvedImageBase + "-front.avif";
        boolean isLandscape = isImageLandscape(c.seasonFolder, resolvedImageBase, "front");
        int ogWidth = isLandscape ? 1680 : 1200;
        int ogHeight = isLandscape ? 1200 : 1680;
        String frontAlt = generateAltText(c, "front");

        data.put("headHtml", SharedTemplates.getHead(browserTitle, metaDesc, ROOT, c.fullRelativePath, frontImgUrl, "", ogWidth, ogHeight, frontAlt));
        data.put("jsonLd", CardSchemaGenerator.generateJsonLd(c, metaDesc, h1Title, overviewPage, resolvedImageBase, faqItems));
        String collectionName = "Collection";
        String activeNav = "collection";
        if ("Flawless.html".equals(overviewPage)) {
            collectionName = "Flawless";
            activeNav = "flawless";
        } else if ("Baseball.html".equals(overviewPage)) {
            collectionName = "Baseball";
            activeNav = "baseball";
        } else if ("Panini.html".equals(overviewPage)) {
            collectionName = "Panini";
            activeNav = "panini";
        } else if ("Wantlist.html".equals(overviewPage)) {
            collectionName = "Wantlist";
            activeNav = "wantlist";
        }

        data.put("topNavHtml", SharedTemplates.getTopNav(ROOT, activeNav));

        List<Map<String, String>> breadcrumbItems = new ArrayList<>();
        breadcrumbItems.add(Map.of("name", "Home", "link", ROOT + "index.html"));
        breadcrumbItems.add(Map.of("name", collectionName, "link", ROOT + overviewPage));
        breadcrumbItems.add(Map.of("name", c.get("Season"), "link", ROOT + overviewPage + "#" + c.seasonFolder.toLowerCase()));
        breadcrumbItems.add(Map.of("name", h1Title, "link", ""));
        data.put("breadcrumbHtml", SharedTemplates.getBreadcrumb(breadcrumbItems));

        data.put("footerHtml", SharedTemplates.getFooter(ROOT));

        data.put("overviewPage", overviewPage);
        data.put("prevLink", prev != null ? "../" + prev.seasonFolder + "/" + prev.filename : null);
        data.put("nextLink", next != null ? "../" + next.seasonFolder + "/" + next.filename : null);

        data.put("h1Title", h1Title);
        data.put("h1Html", generateH1Html(c));
        data.put("aiSnapshotText", generateAiSnapshotText(c));

        data.put("frontImgPath", frontImgPath);
        data.put("backImgPath", backImgPath);
        data.put("frontAlt", generateAltText(c, "front"));
        data.put("backAlt", generateAltText(c, "back"));
        data.put("frontImgTitle", getPrimaryPlayer(c) + " Private Collection - Front scan: " + formatMulti(c.get("Player")) + " " + c.get("Season") + " " + c.get("Brand") + " " + c.get("Variant"));
        data.put("backImgTitle", getPrimaryPlayer(c) + " Private Collection - Back scan: " + formatMulti(c.get("Player")) + " " + c.get("Season") + " " + c.get("Brand") + " " + c.get("Variant"));

        data.put("player", isValid(c.get("Player")) ? formatMulti(c.get("Player")) : "-");
        data.put("season", isValid(c.get("Season")) ? c.get("Season") : "-");
        data.put("team", isValid(c.get("Team")) ? formatMulti(c.get("Team")) : "-");
        data.put("company", isValid(c.get("Company")) ? c.get("Company") : "-");
        data.put("brand", isValid(c.get("Brand")) ? c.get("Brand") : "-");
        data.put("theme", isValid(c.get("Theme")) ? c.get("Theme") : "-");
        data.put("variant", isValid(c.get("Variant")) ? c.get("Variant") : "-");
        data.put("number", isValid(c.get("Number")) ? c.get("Number") : "-");
        data.put("rookie", c.has("Rookie") ? c.get("Rookie") : "-");
        data.put("memorabilia", c.has("Memorabilia") ? c.get("Memorabilia") : "-");
        data.put("autograph", c.has("Autograph") ? c.get("Autograph") : "-");

        String combined = c.get("Serial/Print Run");
        String serialDisplay = "—";
        if (isValid(combined)) {
            serialDisplay = combined;
        } else if (c.has("Serial") || c.has("Print Run")) {
            serialDisplay = (c.has("Serial") ? c.get("Serial") : "—") + " / " + (c.has("Print Run") ? c.get("Print Run") : "—");
        }
        data.put("serialDisplay", serialDisplay);
        data.put("packOdds", isValid(c.get("Pack Odds")) ? c.get("Pack Odds") : (isValid(c.get("Ratio")) ? c.get("Ratio") : "—"));

        String grading = c.get("Grading Co.") + " " + c.get("Grade");
        data.put("grading", (grading.trim().length() > 1 && !grading.trim().equals("null null")) ? grading : "");

        data.put("hobbyTrivia", triviaManager.getTrivia("hobbyTrivia", c.attributes));
        data.put("techTrivia", triviaManager.getTrivia("techTrivia", c.attributes));
        data.put("playerHighlights", getSeasonHighlights(c, overviewPage));
        data.put("eraContext", getEraContext(c, overviewPage));
        String primaryP = CardMetadataRenderer.getPrimaryPlayerName(c.get("Player"));
        boolean isBaseball = "Baseball.html".equals(overviewPage) || CardMetadataRenderer.isBaseballPlayer(primaryP);
        data.put("eraTitle", isBaseball ? "&#x26BE; MLB Era & Pop Culture" : "&#x1F3C0; NBA Era & Pop Culture");
        data.put("cardBackText", "");

        List<Map<String, String>> sameBrandCards = findSameBrandCards(c, cardIndex, 6);
        Set<String> brandCardIds = sameBrandCards.stream().map(m -> m.get("stableId")).filter(Objects::nonNull).collect(Collectors.toSet());
        List<Map<String, String>> sameCompanyCards = findSameCompanyCards(c, cardIndex, brandCardIds, 6);

        String sameBrandTitle = isValid(c.get("Season")) ? "More from " + c.get("Season") + " " + c.get("Brand") : "More from " + c.get("Brand");
        String sameCompanyTitle = isValid(c.get("Season")) ? "More from " + c.get("Season") + " " + c.get("Company") : "More from " + c.get("Company");

        data.put("sameBrandCards", sameBrandCards);
        data.put("sameBrandTitle", sameBrandTitle);
        data.put("sameCompanyCards", sameCompanyCards);
        data.put("sameCompanyTitle", sameCompanyTitle);

        data.put("relatedCards", findRelatedCards(c, cardIndex, 6, rareCardIds));
        data.put("externalLinks", generateExternalLinks(c));

        data.put("faqHtml", faqHtml);
        data.put("firebaseConfig", firebaseConfigManager.getConfig());

        String fullCardUrl = BASE_URL + "/cards/" + c.seasonFolder + "/" + c.filename;
        String fullImageUrl = BASE_URL + "/" + frontImgPath.replace("../../", "");
        String bbCode = "[url=" + fullCardUrl + "][img]" + fullImageUrl + "[/img][/url]\n[b]" + h1Title + "[/b]";
        String markdownCode = "[![" + h1Title + "](" + fullImageUrl + ")](" + fullCardUrl + ")";

        data.put("fullCardUrl", fullCardUrl);
        data.put("fullImageUrl", fullImageUrl);
        data.put("bbCode", bbCode);
        data.put("markdownCode", markdownCode);
        data.put("cardStableId", c.stableId);

        // Collector & Pricing Suite data
        String sparklineSvg = SvgSparklineGenerator.generateSparkline(c.priceHistory, c.stableId);
        data.put("sparklineSvg", sparklineSvg);
        data.put("hasPriceHistory", !c.priceHistory.isEmpty());
        data.put("priceHistory", c.priceHistory);
        data.put("estimatedValueFormatted", CardPricingService.formatUsd(c.estimatedValue));
        data.put("lastSoldPriceFormatted", CardPricingService.formatUsd(c.lastSoldPrice));
        data.put("purchasePriceFormatted", CardPricingService.formatUsd(c.purchasePrice));
        data.put("beckettValueFormatted", CardPricingService.formatUsd(c.beckettValue));
        data.put("hasBeckettValue", c.beckettValue != null && c.beckettValue > 0);
        data.put("isBeckettEstimated", c.estimatedValue != null && c.beckettValue != null && c.estimatedValue.equals(c.beckettValue) && c.lastSoldPrice == null);
        data.put("lastSoldDate", c.lastSoldDate != null ? c.lastSoldDate : "");

        Double growthPct = CardPricingService.calculateGrowthPct(c);
        if (growthPct != null) {
            data.put("growthPctFormatted", String.format(Locale.US, "%s%.1f%%", growthPct >= 0 ? "+" : "", growthPct));
            data.put("isGrowthPositive", growthPct >= 0);
        } else {
            data.put("growthPctFormatted", "");
            data.put("isGrowthPositive", true);
        }
        data.put("hasPricing", (c.estimatedValue != null && c.estimatedValue > 0)
                || (c.lastSoldPrice != null && c.lastSoldPrice > 0)
                || (c.purchasePrice != null && c.purchasePrice > 0)
                || (c.beckettValue != null && c.beckettValue > 0)
                || (c.priceHistory != null && !c.priceHistory.isEmpty()));

        data.put("point130Url", MarketPriceFetcher.build130PointUrl(c));
        data.put("ebaySoldUrl", MarketPriceFetcher.buildEbaySoldUrl(c));
        data.put("psaAprUrl", MarketPriceFetcher.buildPsaAprUrl(c));
        data.put("fanaticsUrl", MarketPriceFetcher.buildFanaticsCollectUrl(c));

        data.put("certNumber", c.certNumber != null ? c.certNumber : "");
        data.put("verificationUrl", c.getVerificationUrl() != null ? c.getVerificationUrl() : "");
        data.put("popTotal", c.popTotal != null ? String.valueOf(c.popTotal) : "");
        data.put("popHigher", c.popHigher != null ? String.valueOf(c.popHigher) : "");
        data.put("hasPopReport", c.popTotal != null || c.popHigher != null || (c.certNumber != null && !c.certNumber.isBlank()) || c.isGraded());


        data.put("isJerseyNumber", c.isJerseyNumberMatch());
        data.put("isOneOfOne", c.isOneOfOne());
        data.put("isBookendSerial", c.isBookendSerial());
        data.put("isRefractorOrFoil", c.isRefractorOrFoil());

        try {
            Template template = fmConfig.getTemplate("card-detail.ftlh");
            StringWriter sw = new StringWriter(131072);
            template.process(data, sw);
            String finalHtml = sw.toString();

            boolean isCardModified = true;
            if (timestampTracker != null && finalHtml.contains("[[STABLE_TIME]]")) {
                String relativeOutputPath = Paths.get("output").toUri().relativize(path.toUri()).getPath();
                isCardModified = timestampTracker.isModified(relativeOutputPath, finalHtml);
                String stableTime = timestampTracker.getStableTimestamp(relativeOutputPath, finalHtml);
                finalHtml = finalHtml.replace("[[STABLE_TIME]]", stableTime);
            }

            if (finalHtml.contains("{{CONSENT_BANNER}}")) {
                finalHtml = finalHtml.replace("{{CONSENT_BANNER}}", SharedTemplates.getConsentBanner(ROOT));
            }

            if (isCardModified || !Files.exists(path)) {
                Files.writeString(path, finalHtml, StandardCharsets.UTF_8);
            }
            if (isCardModified) {
                IndexNowService.queueUrl(fullCardUrl);
            }

        } catch (Exception e) {
            log.error("Error generating detail page for " + path, e);
        }
    }

    public static String generateBrowserTitle(CardData c, String overviewPage) {
        return CardMetadataRenderer.generateBrowserTitle(c, overviewPage);
    }

    public static String generateH1(CardData c) {
        return CardMetadataRenderer.generateH1(c);
    }

    public static String generateH1Html(CardData c) {
        return CardMetadataRenderer.generateH1Html(c);
    }

    public static String generateMetaDescription(CardData c) {
        return CardMetadataRenderer.generateMetaDescription(c);
    }

    public static String generateAltText(CardData c, String view) {
        return CardMetadataRenderer.generateAltText(c, view);
    }

    public static String generateAiSnapshotText(CardData c) {
        return CardMetadataRenderer.generateAiSnapshotText(c);
    }

    public static List<Map<String, String>> findRelatedCards(CardData target, List<CardData> pool, int limit, Set<String> rareCardIds) {
        return CardMetadataRenderer.findRelatedCards(target, new CardIndex(pool), limit, rareCardIds);
    }

    public static List<Map<String, String>> findRelatedCards(CardData target, CardIndex index, int limit, Set<String> rareCardIds) {
        return CardMetadataRenderer.findRelatedCards(target, index, limit, rareCardIds);
    }

    public static boolean isRareParallel(CardData c) {
        return CardMetadataRenderer.isRareParallel(c);
    }

    public static List<Map<String, String>> generateExternalLinks(CardData c) {
        return CardMetadataRenderer.generateExternalLinks(c);
    }

    public static String getSeasonHighlights(CardData c, String overviewPage) {
        return CardMetadataRenderer.getSeasonHighlights(c, overviewPage, triviaManager);
    }

    public static String getEraContext(CardData c, String overviewPage) {
        return CardMetadataRenderer.getEraContext(c, overviewPage, triviaManager);
    }

    public static String cleanPlayerName(String player) {
        return CardData.cleanPlayerName(player);
    }

    private static String getPrimaryPlayer(CardData c) {
        return CardMetadataRenderer.getPrimaryPlayer(c);
    }

    private static String formatMulti(String val) {
        return CardUtils.formatMulti(val);
    }

    private static boolean isValid(String value) {
        return CardUtils.isValidForDisplay(value);
    }


}
