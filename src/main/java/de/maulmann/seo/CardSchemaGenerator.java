package de.maulmann.seo;


import static de.maulmann.core.CardUtils.escapeHtml;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import de.maulmann.core.CardUtils;
import de.maulmann.media.CardImageResolver;
import de.maulmann.model.CardData;
import de.maulmann.seo.TriviaManager.FaqItem;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

/**
 * Isolated service for generating JSON-LD Schema.org metadata and FAQ sections for card detail pages.
 */
public class CardSchemaGenerator {

    private static final String BASE_URL = CardUtils.BASE_URL;
    private static final TriviaManager TRIVIA_MANAGER = TriviaManager.getInstance();
    private static final Path RATING_CACHE_PATH = Paths.get("output", "rating-cache.properties");

    /**
     * Current immutable rating snapshot; {@code null} until first use. Readers (the per-card hot path) take a
     * lock-free volatile read of a fully-built snapshot, writers publish a new snapshot atomically, so a
     * reader can never observe a half-loaded cache.
     */
    private static volatile RatingCache ratingCache;

    /** (Re)loads the snapshot from {@code output/rating-cache.properties}; never throws. */
    public static synchronized void loadRatingCache() {
        ratingCache = RatingCache.load(RATING_CACHE_PATH);
    }

    /** Test/injection hook: adds or replaces one raw {@code "count:sum"} entry. */
    public static synchronized void setRatingProperty(String key, String value) {
        RatingCache current = ratingCache;
        ratingCache = (current != null ? current : RatingCache.empty()).with(key, value);
    }

    public static synchronized void clearRatingCache() {
        ratingCache = RatingCache.empty();
    }

    public record CachedRatingData(long ratingCount, double ratingSum, double average, double percentage) {}

    public static CachedRatingData getCachedRating(CardData c) {
        if (c == null) return RatingCache.NONE;
        RatingCache snapshot = ratingCache;
        if (snapshot == null) {
            synchronized (CardSchemaGenerator.class) {
                if (ratingCache == null) {
                    loadRatingCache();
                }
                snapshot = ratingCache;
            }
        }
        return snapshot.lookup(c.stableId, c.filename);
    }

    public static List<FaqItem> computeFaqItems(CardData c) {
        List<FaqItem> items = new ArrayList<>();

        String player = c.get("Player");
        if (player != null && player.contains(",")) player = player.split(",")[0].trim();

        String season = c.get("Season");
        String company = c.get("Company");
        String brand = c.get("Brand");
        String theme = c.get("Theme");

        String fullSet = (CardSchemaNodes.isValid(theme) ? theme + " " : "") + (CardSchemaNodes.isValid(c.get("Variant")) ? c.get("Variant") : "Base");
        String uniqueQuestion = "Why is this " + season + " " + brand + " " + fullSet + " card significant?";
        StringBuilder uniqueAns = new StringBuilder();

        if (CardSchemaNodes.isHolyGrail(c)) {
            uniqueAns.append("This card is considered a 'Holy Grail' insert in 90s basketball card collecting. Produced by ").append(company)
                    .append(" during the ").append(season).append(" season, its legendarily low print run and iconic design make it a focal point of our collection.");
        } else if (c.has("Variant") && c.get("Variant").toLowerCase().contains("refractor")) {
            uniqueAns.append("Utilizing ").append(company).append("'s iconic Chromium technology, the light-diffracting coating gives this card a stunning rainbow sheen under direct light.");
        } else if (c.has("Autograph") && c.get("Autograph").equalsIgnoreCase("Yes")) {
            uniqueAns.append("Featuring a certified signature guaranteed by ").append(company).append(", it bridges authentic player memorabilia with high-end card design.");
        } else {
            uniqueAns.append("Produced by ").append(company).append(", it stands out as an authentic piece of ").append(season).append(" basketball hobby history in this private collection.");
        }

        items.add(new FaqItem(uniqueQuestion, uniqueAns.toString()));

        if (CardSchemaNodes.isHolyGrail(c)) {
            items.add(new FaqItem("Is this a 'Holy Grail' card?", "Yes, this card belongs to one of the most prestigious parallel series in the hobby. These are extremely rare and heavily targeted by high-end collectors."));
        }

        String combined = c.get("Serial/Print Run");
        if (CardSchemaNodes.isValid(combined)) {
            items.add(new FaqItem("How rare is this specific card?", "This card is serially numbered " + combined + ", making it a strictly limited edition collectible."));
        } else if (c.has("Serial")) {
            String serialVal = c.get("Serial");
            String printRunVal = c.get("Print Run");
            String text = CardSchemaNodes.isValid(printRunVal) ?
                    "This card is serially numbered " + serialVal + " out of a total print run of " + printRunVal + "." :
                    "This card is serially numbered " + serialVal + ", making it a strictly limited edition collectible.";
            items.add(new FaqItem("How rare is this specific card?", text));
        }

        if (c.has("Pack Odds")) {
            items.add(new FaqItem("What are the pack insertion odds for this card?",
                    "This card features an official factory pack insertion ratio of " + c.get("Pack Odds") + ", making it a rare and coveted find from original packs."));
        }

        if (c.has("Rookie")) {
            String rookieAns = c.get("Rookie").equalsIgnoreCase("Yes") ?
                    "Yes, this is an official Rookie Card (RC) from " + player + "'s debut season, holding premium value for collectors." :
                    "No, this card was released during the " + season + " season, which was not " + player + "'s debut season.";
            items.add(new FaqItem("Is this a " + player + " Rookie Card?", rookieAns));
        }

        if (c.has("Autograph") && c.get("Autograph").equalsIgnoreCase("Yes")) {
            items.add(new FaqItem("Is the autograph authentic?", "Yes, this card features a manufacturer-certified autograph guaranteed by " + company + "."));
        }

        if (c.has("Grade")) {
            items.add(new FaqItem("Is this card professionally graded?", "Yes, this card has been graded by " + c.get("Grading Co.") + " and received a condition score of " + c.get("Grade") + "."));
        }

        List<FaqItem> rookieFaqs = TRIVIA_MANAGER.getFaqs("rookieFaq", c.attributes);
        items.addAll(rookieFaqs);

        return items;
    }

    public static String generateFaqHtml(CardData c) {
        return generateFaqHtml(computeFaqItems(c));
    }

    public static String generateFaqHtml(List<FaqItem> items) {
        if (items == null || items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (FaqItem item : items) {
            sb.append(createFaqItem(item.question(), item.answer()));
        }
        return sb.toString();
    }

    private static String createFaqItem(String question, String answer) {
        return "<details class=\"faq-details\"><summary class=\"faq-summary\">" + escapeHtml(question) + "</summary><p class=\"faq-answer\">" + escapeHtml(answer) + "</p></details>";
    }

    public static String generateJsonLd(CardData c, String desc, String h1Title, String overviewPage, String imageBaseName, String faqHtml) {
        List<FaqItem> faqItems = null;
        if (faqHtml != null && !faqHtml.isEmpty()) {
            faqItems = new ArrayList<>();
            Document doc = Jsoup.parseBodyFragment(faqHtml);
            Elements details = doc.select("details");
            for (Element detail : details) {
                String q = detail.select("summary").text();
                String a = detail.select("p").text();
                if (!q.isEmpty() || !a.isEmpty()) {
                    faqItems.add(new FaqItem(q, a));
                }
            }
        }
        return generateJsonLd(c, desc, h1Title, overviewPage, imageBaseName, faqItems);
    }

    public static String generateJsonLd(CardData c, String desc, String h1Title, String overviewPage, String imageBaseName, List<FaqItem> faqItems) {
        boolean hasFrontScan = CardImageResolver.hasScanOrUnindexed(c.seasonFolder, imageBaseName, "front");
        boolean hasBackScan = CardImageResolver.hasScanOrUnindexed(c.seasonFolder, imageBaseName, "back");
        return generateJsonLd(c, desc, h1Title, overviewPage, imageBaseName, faqItems, hasFrontScan, hasBackScan);
    }

    public static String generateJsonLd(
            CardData c,
            String desc,
            String h1Title,
            String overviewPage,
            String imageBaseName,
            List<FaqItem> faqItems,
            boolean hasFrontScan,
            boolean hasBackScan) {
        String frontImgUrl = BASE_URL + "/images/" + c.seasonFolder + "/" + imageBaseName + "-front.avif";
        String backImgUrl = BASE_URL + "/images/" + c.seasonFolder + "/" + imageBaseName + "-back.avif";
        String cardUrl = BASE_URL + "/cards/" + c.seasonFolder + "/" + c.filename;
        String artworkName = CardMetadataRenderer.buildCanonicalCardLabel(c);
        if (artworkName.isBlank()) {
            artworkName = h1Title;
        }

        // Determine matching collection name for breadcrumb
        String collectionName = switch (overviewPage != null ? overviewPage : "") {
            case "Flawless.html" -> "Flawless";
            case "Baseball.html" -> "Baseball";
            case "Panini.html" -> "Panini";
            case "Wantlist.html" -> "Wantlist";
            default -> "Collection";
        };

        ObjectNode doc = JsonLd.object();
        doc.put("@context", "https://schema.org");
        ArrayNode graph = doc.putArray("@graph");

        // 1. BreadcrumbList
        List<Map<String, String>> bcItems = new ArrayList<>();
        bcItems.add(Map.of("name", "Home", "link", BASE_URL + "/"));
        bcItems.add(Map.of("name", collectionName, "link", BASE_URL + "/" + overviewPage));
        bcItems.add(Map.of("name", c.get("Season"), "link", BASE_URL + "/" + overviewPage + "#" + c.seasonFolder.toLowerCase()));
        bcItems.add(Map.of("name", h1Title, "link", cardUrl));
        graph.add(JsonLd.breadcrumb(bcItems, cardUrl + "#breadcrumb"));

        // 2. ItemPage Node
        ObjectNode page = graph.addObject();
        page.put("@type", "ItemPage");
        page.put("@id", cardUrl + "#webpage");
        page.put("url", cardUrl);
        page.put("name", JsonLd.s(h1Title));
        page.put("description", JsonLd.s(desc));
        if (c.lastSoldDate != null && !c.lastSoldDate.isBlank()) {
            page.put("dateModified", c.lastSoldDate);
        }
        if (hasFrontScan) {
            boolean isLandscape = CardImageResolver.isImageLandscape(c.seasonFolder, imageBaseName, "front");
            ObjectNode primaryImage = page.putObject("primaryImageOfPage");
            primaryImage.put("@type", "ImageObject");
            primaryImage.put("@id", cardUrl + "#primaryimage");
            primaryImage.put("url", frontImgUrl);
            primaryImage.put("contentUrl", frontImgUrl);
            primaryImage.put("width", isLandscape ? 1680 : 1200);
            primaryImage.put("height", isLandscape ? 1200 : 1680);
            primaryImage.put("caption", JsonLd.s(CardMetadataRenderer.generateCaption(c, "front")));
        }
        page.putObject("breadcrumb").put("@id", cardUrl + "#breadcrumb");

        // 3. VisualArtwork
        graph.add(CardSchemaNodes.buildArtwork(c, desc, artworkName, cardUrl, frontImgUrl, backImgUrl, hasFrontScan, hasBackScan));

        // 4. FAQPage (if present)
        if (faqItems != null && !faqItems.isEmpty()) {
            ObjectNode faq = graph.addObject();
            faq.put("@type", "FAQPage");
            faq.put("name", "Frequently Asked Questions");
            ArrayNode questions = faq.putArray("mainEntity");
            for (FaqItem item : faqItems) {
                JsonLd.addQuestion(questions, item.question(), item.answer());
            }
        }

        // 5. Product Schema (Active JSON-LD once a rating exists, inert template otherwise; no Offer because private collection)
        CachedRatingData cachedData = getCachedRating(c);
        long ratingCount = cachedData.ratingCount();
        boolean hasCachedRating = ratingCount > 0;

        ObjectNode product = CardSchemaNodes.buildProduct(c, desc, artworkName, cardUrl, frontImgUrl, backImgUrl, hasFrontScan, hasBackScan);
        if (hasCachedRating) {
            product.set("aggregateRating", JsonLd.aggregateRating(Math.clamp(cachedData.average(), 1.0, 5.0), ratingCount));
        }

        String productOpen = hasCachedRating
                ? JsonLd.LD_JSON_OPEN
                : "<script type=\"application/json\" id=\"product-schema-template\">";
        return JsonLd.script(JsonLd.LD_JSON_OPEN, doc) + JsonLd.script(productOpen, product);
    }

    /** Rainbow tracker page JSON-LD; implementation lives in {@link RainbowSchema}. */
    public static String generateRainbowJsonLd(List<Map<String, Object>> rainbowSets) {
        return RainbowSchema.generate(rainbowSets);
    }
}
