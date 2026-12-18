package de.maulmann.pages;


import de.maulmann.core.CardUtils;
import de.maulmann.core.SharedTemplates;
import de.maulmann.firebase.FirebaseConfigManager;
import de.maulmann.market.CardPricingService;
import de.maulmann.market.MarketPriceFetcher;
import de.maulmann.media.CardImageResolver;
import de.maulmann.media.SvgSparklineGenerator;
import de.maulmann.model.CardData;
import de.maulmann.model.CardIndex;
import de.maulmann.seo.CardMetadataRenderer;
import de.maulmann.seo.CardSchemaGenerator;
import de.maulmann.seo.TriviaManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Assembles the FreeMarker data model for one card detail page ({@code card-detail.ftlh}).
 *
 * <p>Extracted from the former 200-line {@code CardPageGenerator.createSubPage}, which was a single run of
 * {@code data.put(...)} calls. The model is now built in named sections (SEO head, navigation, specs, editorial
 * content, related cards, sharing, pricing, certification) so each concern can be read and tested on its own.
 * Keys and values are unchanged: the template output of every card page is byte-identical.
 *
 * <p>Stateless and thread-safe; it is called from many virtual threads during page generation.
 */
final class CardPageModel {

    private static final String BASE_URL = CardUtils.BASE_URL;
    private static final String ROOT = CardPageGenerator.ROOT;
    private static final String RELATIVE_IMAGES_PATH = "../../images";
    private static final TriviaManager TRIVIA = TriviaManager.getInstance();
    private static final FirebaseConfigManager FIREBASE_CONFIG = new FirebaseConfigManager();

    /** Display name and top-nav id of the collection a card belongs to, derived from its overview page. */
    record Collection(String name, String navId) {
        static Collection of(String overviewPage) {
            return switch (overviewPage == null ? "" : overviewPage) {
                case "Flawless.html" -> new Collection("Flawless", "flawless");
                case "Baseball.html" -> new Collection("Baseball", "baseball");
                case "Panini.html" -> new Collection("Panini", "panini");
                case "Wantlist.html" -> new Collection("Wantlist", "wantlist");
                default -> new Collection("Collection", "collection");
            };
        }
    }

    private CardPageModel() {}

    static Map<String, Object> build(
            CardData c, CardData prev, CardData next, CardIndex cardIndex, String overviewPage, Set<String> rareCardIds) {
        Map<String, Object> data = new HashMap<>();
        String h1Title = CardMetadataRenderer.generateH1(c);

        String resolvedImageBase = CardImageResolver.resolveDiskImageBase(c.seasonFolder, c.getRawImageBase(), c);
        String frontImgPath = RELATIVE_IMAGES_PATH + "/" + c.seasonFolder + "/" + resolvedImageBase + "-front.avif";
        String backImgPath = RELATIVE_IMAGES_PATH + "/" + c.seasonFolder + "/" + resolvedImageBase + "-back.avif";

        data.put("cardId", c.stableId);
        data.put("cardStableId", c.stableId);
        addRating(data, c);
        addSeoHead(data, c, overviewPage, h1Title, resolvedImageBase);
        addNavigation(data, c, prev, next, overviewPage, h1Title);
        addTitlesAndImages(data, c, h1Title, frontImgPath, backImgPath);
        addSpecs(data, c);
        addEditorial(data, c, overviewPage);
        addRelatedCards(data, c, cardIndex, rareCardIds);
        addSharing(data, c, h1Title, frontImgPath);
        addPricing(data, c);
        addCertification(data, c);
        return data;
    }

    /** Server-rendered initial rating; the page script refreshes it from Firestore. */
    private static void addRating(Map<String, Object> data, CardData c) {
        CardSchemaGenerator.CachedRatingData cachedRating = CardSchemaGenerator.getCachedRating(c);
        data.put("initialRatingCount", cachedRating.ratingCount());
        data.put("initialRatingAverage", String.format(Locale.US, "%.1f", cachedRating.average()));
        data.put("initialRatingPercentage", (int) Math.round(cachedRating.percentage()));
    }

    /** {@code <head>} markup (title, description, Open Graph with orientation-aware size) and JSON-LD. */
    private static void addSeoHead(Map<String, Object> data, CardData c, String overviewPage, String h1Title, String resolvedImageBase) {
        String browserTitle = CardMetadataRenderer.generateBrowserTitle(c, overviewPage);
        String metaDesc = CardMetadataRenderer.generateMetaDescription(c);

        var faqItems = CardSchemaGenerator.computeFaqItems(c);
        data.put("faqHtml", CardSchemaGenerator.generateFaqHtml(faqItems));

        String frontImgUrl = BASE_URL + "/images/" + c.seasonFolder + "/" + resolvedImageBase + "-front.avif";
        boolean hasFrontScan = CardImageResolver.hasScanOrUnindexed(c.seasonFolder, resolvedImageBase, "front");
        boolean hasBackScan = CardImageResolver.hasScanOrUnindexed(c.seasonFolder, resolvedImageBase, "back");
        String ogImgUrl = hasFrontScan ? frontImgUrl : BASE_URL + "/" + CardUtils.DEFAULT_IMAGE;
        boolean isLandscape = hasFrontScan && CardImageResolver.isImageLandscape(c.seasonFolder, resolvedImageBase, "front");
        int ogWidth = isLandscape ? 1680 : 1200;
        int ogHeight = isLandscape ? 1200 : 1680;
        String frontAlt = CardMetadataRenderer.generateAltText(c, "front");
        String richDescription = CardMetadataRenderer.generateAiSnapshotText(c);

        data.put("headHtml", SharedTemplates.getHead(browserTitle, metaDesc, ROOT, c.fullRelativePath, ogImgUrl, "", ogWidth, ogHeight, frontAlt));
        data.put("jsonLd", CardSchemaGenerator.generateJsonLd(c, richDescription, h1Title, overviewPage, resolvedImageBase, faqItems, hasFrontScan, hasBackScan));
    }

    /** Top navigation, breadcrumb, footer and the previous/next card links used for prefetching. */
    private static void addNavigation(Map<String, Object> data, CardData c, CardData prev, CardData next, String overviewPage, String h1Title) {
        Collection collection = Collection.of(overviewPage);
        data.put("topNavHtml", SharedTemplates.getTopNav(ROOT, collection.navId()));

        List<Map<String, String>> breadcrumbItems = new ArrayList<>();
        breadcrumbItems.add(Map.of("name", "Home", "link", ROOT + "index.html"));
        breadcrumbItems.add(Map.of("name", collection.name(), "link", ROOT + overviewPage));
        breadcrumbItems.add(Map.of("name", c.get("Season"), "link", ROOT + overviewPage + "#" + c.seasonFolder.toLowerCase()));
        breadcrumbItems.add(Map.of("name", h1Title, "link", ""));
        data.put("breadcrumbHtml", SharedTemplates.getBreadcrumb(breadcrumbItems));

        data.put("footerHtml", SharedTemplates.getFooter(ROOT));

        data.put("overviewPage", overviewPage);
        data.put("prevLink", prev != null ? "../" + prev.seasonFolder + "/" + prev.filename : null);
        data.put("nextLink", next != null ? "../" + next.seasonFolder + "/" + next.filename : null);
    }

    private static void addTitlesAndImages(Map<String, Object> data, CardData c, String h1Title, String frontImgPath, String backImgPath) {
        data.put("h1Title", h1Title);
        data.put("h1Html", CardMetadataRenderer.generateH1Html(c));
        data.put("aiSnapshotText", CardMetadataRenderer.generateAiSnapshotText(c));

        data.put("frontImgPath", frontImgPath);
        data.put("backImgPath", backImgPath);
        data.put("frontAlt", CardMetadataRenderer.generateAltText(c, "front"));
        data.put("backAlt", CardMetadataRenderer.generateAltText(c, "back"));
        data.put("frontImgTitle", CardMetadataRenderer.generateImgTitle(c, "front"));
        data.put("backImgTitle", CardMetadataRenderer.generateImgTitle(c, "back"));
        data.put("frontCaption", CardMetadataRenderer.generateCaption(c, "front"));
        data.put("backCaption", CardMetadataRenderer.generateCaption(c, "back"));

        String resolvedImageBase = CardImageResolver.resolveDiskImageBase(c.seasonFolder, c.getRawImageBase(), c);
        boolean hasFrontScan = CardImageResolver.hasScanOrUnindexed(c.seasonFolder, resolvedImageBase, "front");
        boolean hasBackScan = CardImageResolver.hasScanOrUnindexed(c.seasonFolder, resolvedImageBase, "back");
        boolean frontLandscape = hasFrontScan && CardImageResolver.isImageLandscape(c.seasonFolder, resolvedImageBase, "front");
        boolean backLandscape = hasBackScan && CardImageResolver.isImageLandscape(c.seasonFolder, resolvedImageBase, "back");
        data.put("hasFrontScan", hasFrontScan);
        data.put("hasBackScan", hasBackScan);
        data.put("frontImgWidth", frontLandscape ? 840 : 600);
        data.put("frontImgHeight", frontLandscape ? 600 : 840);
        data.put("backImgWidth", backLandscape ? 840 : 600);
        data.put("backImgHeight", backLandscape ? 600 : 840);
        data.put("frontOrientationClass", frontLandscape ? "is-landscape" : "is-portrait");
        data.put("buildId", SharedTemplates.getBuildId());
    }

    /** The specification table: every value falls back to "-" when it is not meaningful for display. */
    private static void addSpecs(Map<String, Object> data, CardData c) {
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

        data.put("serialDisplay", serialDisplay(c));
        data.put("packOdds", isValid(c.get("Pack Odds")) ? c.get("Pack Odds") : (isValid(c.get("Ratio")) ? c.get("Ratio") : "—"));

        String grading = c.get("Grading Co.") + " " + c.get("Grade");
        data.put("grading", (grading.trim().length() > 1 && !grading.trim().equals("null null")) ? grading : "");
    }

    /** Combined "serial / print run" text, preferring the pre-combined attribute. */
    static String serialDisplay(CardData c) {
        String combined = c.get("Serial/Print Run");
        if (isValid(combined)) {
            return combined;
        }
        if (c.has("Serial") || c.has("Print Run")) {
            return (c.has("Serial") ? c.get("Serial") : "—") + " / " + (c.has("Print Run") ? c.get("Print Run") : "—");
        }
        return "—";
    }

    /** Trivia, season highlights and the era blurb (MLB vs. NBA flavour). */
    private static void addEditorial(Map<String, Object> data, CardData c, String overviewPage) {
        data.put("hobbyTrivia", TRIVIA.getTrivia("hobbyTrivia", c.attributes));
        data.put("techTrivia", TRIVIA.getTrivia("techTrivia", c.attributes));
        data.put("playerHighlights", CardMetadataRenderer.getSeasonHighlights(c, overviewPage, TRIVIA));
        data.put("eraContext", CardMetadataRenderer.getEraContext(c, overviewPage, TRIVIA));
        String primaryP = CardMetadataRenderer.getPrimaryPlayerName(c.get("Player"));
        boolean isBaseball = "Baseball.html".equals(overviewPage) || CardMetadataRenderer.isBaseballPlayer(primaryP);
        data.put("eraTitle", isBaseball ? "&#x26BE; MLB Era & Pop Culture" : "&#x1F3C0; NBA Era & Pop Culture");
        data.put("cardBackText", "");
    }

    /** "More from this brand / company" blocks, the related-card strip and external marketplace links. */
    private static void addRelatedCards(Map<String, Object> data, CardData c, CardIndex cardIndex, Set<String> rareCardIds) {
        List<Map<String, String>> sameBrandCards = RelatedCardFinder.findSameBrandCards(c, cardIndex, 6);
        Set<String> brandCardIds = sameBrandCards.stream().map(m -> m.get("stableId")).filter(Objects::nonNull).collect(Collectors.toSet());
        List<Map<String, String>> sameCompanyCards = RelatedCardFinder.findSameCompanyCards(c, cardIndex, brandCardIds, 6);

        String sameBrandTitle = isValid(c.get("Season")) ? "More from " + c.get("Season") + " " + c.get("Brand") : "More from " + c.get("Brand");
        String sameCompanyTitle = isValid(c.get("Season")) ? "More from " + c.get("Season") + " " + c.get("Company") : "More from " + c.get("Company");

        data.put("sameBrandCards", sameBrandCards);
        data.put("sameBrandTitle", sameBrandTitle);
        data.put("sameCompanyCards", sameCompanyCards);
        data.put("sameCompanyTitle", sameCompanyTitle);

        data.put("relatedCards", CardMetadataRenderer.findRelatedCards(c, cardIndex, 6, rareCardIds));
        data.put("externalLinks", CardMetadataRenderer.generateExternalLinks(c));
        data.put("firebaseConfig", FIREBASE_CONFIG.getConfig());
    }

    /** Copy-paste share snippets (BBCode and Markdown) and the canonical card/image URLs. */
    private static void addSharing(Map<String, Object> data, CardData c, String h1Title, String frontImgPath) {
        String fullCardUrl = fullCardUrl(c);
        String fullImageUrl = BASE_URL + "/" + frontImgPath.replace("../../", "");
        data.put("fullCardUrl", fullCardUrl);
        data.put("fullImageUrl", fullImageUrl);
        data.put("bbCode", "[url=" + fullCardUrl + "][img]" + fullImageUrl + "[/img][/url]\n[b]" + h1Title + "[/b]");
        data.put("markdownCode", "[![" + h1Title + "](" + fullImageUrl + ")](" + fullCardUrl + ")");
    }

    /** Canonical absolute URL of a card page; also what is submitted to IndexNow. */
    static String fullCardUrl(CardData c) {
        return BASE_URL + "/cards/" + c.seasonFolder + "/" + c.filename;
    }

    /** Collector & pricing suite: sparkline, formatted values, growth and market-lookup links. */
    private static void addPricing(Map<String, Object> data, CardData c) {
        data.put("sparklineSvg", SvgSparklineGenerator.generateSparkline(c.priceHistory, c.stableId));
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
        data.put("hasPricing", hasAnyPricing(c));

        data.put("point130Url", MarketPriceFetcher.build130PointUrl(c));
        data.put("ebaySoldUrl", MarketPriceFetcher.buildEbaySoldUrl(c));
        data.put("psaAprUrl", MarketPriceFetcher.buildPsaAprUrl(c));
        data.put("fanaticsUrl", MarketPriceFetcher.buildFanaticsCollectUrl(c));
    }

    /** True if the card has any price information worth showing the pricing section for. */
    static boolean hasAnyPricing(CardData c) {
        return (c.estimatedValue != null && c.estimatedValue > 0)
                || (c.lastSoldPrice != null && c.lastSoldPrice > 0)
                || (c.purchasePrice != null && c.purchasePrice > 0)
                || (c.beckettValue != null && c.beckettValue > 0)
                || (c.priceHistory != null && !c.priceHistory.isEmpty());
    }

    /** Grading certificate, population report and the special-card flags. */
    private static void addCertification(Map<String, Object> data, CardData c) {
        data.put("certNumber", c.certNumber != null ? c.certNumber : "");
        data.put("verificationUrl", c.getVerificationUrl() != null ? c.getVerificationUrl() : "");
        data.put("popTotal", c.popTotal != null ? String.valueOf(c.popTotal) : "");
        data.put("popHigher", c.popHigher != null ? String.valueOf(c.popHigher) : "");
        data.put("hasPopReport", c.popTotal != null || c.popHigher != null || (c.certNumber != null && !c.certNumber.isBlank()) || c.isGraded());

        data.put("isJerseyNumber", c.isJerseyNumberMatch());
        data.put("isOneOfOne", c.isOneOfOne());
        data.put("isBookendSerial", c.isBookendSerial());
        data.put("isRefractorOrFoil", c.isRefractorOrFoil());
    }

    private static boolean isValid(String value) {
        return CardUtils.isValidForDisplay(value);
    }

    private static String formatMulti(String val) {
        return CardUtils.formatMulti(val);
    }
}
