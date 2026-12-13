package de.maulmann;

import static de.maulmann.CardUtils.escapeHtml;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import de.maulmann.TriviaManager.FaqItem;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

        String fullSet = (isValid(theme) ? theme + " " : "") + (isValid(c.get("Variant")) ? c.get("Variant") : "Base");
        String uniqueQuestion = "Why is this " + season + " " + brand + " " + fullSet + " card significant?";
        StringBuilder uniqueAns = new StringBuilder();

        if (isHolyGrail(c)) {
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

        if (isHolyGrail(c)) {
            items.add(new FaqItem("Is this a 'Holy Grail' card?", "Yes, this card belongs to one of the most prestigious parallel series in the hobby. These are extremely rare and heavily targeted by high-end collectors."));
        }

        String combined = c.get("Serial/Print Run");
        if (isValid(combined)) {
            items.add(new FaqItem("How rare is this specific card?", "This card is serially numbered " + combined + ", making it a strictly limited edition collectible."));
        } else if (c.has("Serial")) {
            String serialVal = c.get("Serial");
            String printRunVal = c.get("Print Run");
            String text = isValid(printRunVal) ?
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
        String frontImgUrl = BASE_URL + "/images/" + c.seasonFolder + "/" + imageBaseName + "-front.avif";
        String backImgUrl = BASE_URL + "/images/" + c.seasonFolder + "/" + imageBaseName + "-back.avif";
        String cardUrl = BASE_URL + "/cards/" + c.seasonFolder + "/" + c.filename;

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
        bcItems.add(Map.of("name", "Home", "link", BASE_URL + "/index.html"));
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
        ObjectNode primaryImage = page.putObject("primaryImageOfPage");
        primaryImage.put("@type", "ImageObject");
        primaryImage.put("@id", cardUrl + "#primaryimage");
        primaryImage.put("url", frontImgUrl);
        primaryImage.put("contentUrl", frontImgUrl);
        primaryImage.put("width", 1200);
        primaryImage.put("height", 1680);
        primaryImage.put("caption", JsonLd.s(h1Title));
        page.putObject("breadcrumb").put("@id", cardUrl + "#breadcrumb");

        // 3. VisualArtwork
        graph.add(buildArtwork(c, desc, h1Title, cardUrl, frontImgUrl, backImgUrl));

        // 4. FAQPage (if present)
        if (faqItems != null && !faqItems.isEmpty()) {
            ObjectNode faq = graph.addObject();
            faq.put("@type", "FAQPage");
            faq.put("name", "Frequently Asked Questions");
            ArrayNode questions = faq.putArray("mainEntity");
            for (FaqItem item : faqItems) {
                addQuestion(questions, item.question(), item.answer());
            }
        }

        // 5. Product Schema (Active JSON-LD once a rating exists, inert template otherwise)
        // Single source of truth for rating parsing (also loads the cache lazily).
        CachedRatingData cachedData = getCachedRating(c);
        long ratingCount = cachedData.ratingCount();
        boolean hasCachedRating = ratingCount > 0;

        ObjectNode product = buildProduct(c, desc, h1Title, cardUrl, frontImgUrl, backImgUrl);
        if (hasCachedRating) {
            product.set("aggregateRating", JsonLd.aggregateRating(Math.clamp(cachedData.average(), 1.0, 5.0), ratingCount));
        }

        String productOpen = hasCachedRating
                ? JsonLd.LD_JSON_OPEN
                : "<script type=\"application/json\" id=\"product-schema-template\">";
        return JsonLd.script(JsonLd.LD_JSON_OPEN, doc) + JsonLd.script(productOpen, product);
    }

    private static ObjectNode buildArtwork(CardData c, String desc, String h1Title, String cardUrl, String frontImgUrl, String backImgUrl) {
        String playerPrimary = c.get("Player");
        if (playerPrimary != null && playerPrimary.contains(",")) playerPrimary = playerPrimary.split(",")[0].trim();
        String companyName = c.get("Company");

        ObjectNode artwork = JsonLd.object();
        artwork.put("@type", "VisualArtwork");
        artwork.put("@id", cardUrl + "#artwork");
        artwork.put("mainEntityOfPage", cardUrl);
        artwork.put("name", JsonLd.s(h1Title));
        artwork.putArray("image").add(frontImgUrl).add(backImgUrl);
        artwork.put("description", JsonLd.s(desc));
        if (isValid(companyName)) {
            ObjectNode creator = artwork.putObject("creator");
            creator.put("@type", "Organization");
            creator.put("name", companyName);
        }

        String year = extractYear(c.get("Season"));
        if (year != null) {
            artwork.put("dateCreated", year);
        }

        String editionInfo = c.get("Serial/Print Run");
        if (!isValid(editionInfo)) {
            if (c.has("Serial") && c.has("Print Run")) {
                editionInfo = c.get("Serial") + " / " + c.get("Print Run");
            } else if (c.has("Print Run")) {
                editionInfo = "Print Run: " + c.get("Print Run");
            } else if (c.has("Serial")) {
                editionInfo = "Serial #" + c.get("Serial");
            }
        }
        if (isValid(editionInfo)) {
            artwork.put("artEdition", editionInfo);
        }

        ObjectNode about = artwork.putObject("about");
        about.put("@type", "Person");
        about.put("name", JsonLd.s(formatMulti(c.get("Player"))));
        if (isValid(playerPrimary) && playerPrimary.equalsIgnoreCase("Juwan Howard")) {
            about.putArray("sameAs")
                    .add("https://www.wikidata.org/wiki/Q358748")
                    .add("https://en.wikipedia.org/wiki/Juwan_Howard")
                    .add("https://www.basketball-reference.com/players/h/howarju01.html")
                    .add("https://www.nba.com/stats/player/434");
            about.put("jobTitle", "Professional Basketball Player & Coach");
            ObjectNode memberOf = about.putObject("memberOf");
            memberOf.put("@type", "SportsOrganization");
            memberOf.put("name", "National Basketball Association");
        } else if (isValid(playerPrimary)) {
            String cleanPrimary = CardPageGenerator.cleanPlayerName(playerPrimary);
            about.put("sameAs", "https://en.wikipedia.org/wiki/" + cleanPrimary.replace(" ", "_"));
        }
        artwork.put("artMedium", "Trading Card");
        String surface = detectArtworkSurface(c);
        if (surface != null) {
            artwork.put("artworkSurface", surface);
        }
        artwork.put("artform", "Sports Memorabilia");
        return artwork;
    }

    private static void addQuestion(ArrayNode questions, String question, String answer) {
        ObjectNode q = questions.addObject();
        q.put("@type", "Question");
        q.put("name", JsonLd.s(question));
        ObjectNode accepted = q.putObject("acceptedAnswer");
        accepted.put("@type", "Answer");
        accepted.put("text", JsonLd.s(answer));
    }

    private static void addProperty(ArrayNode props, String name, String value) {
        ObjectNode p = props.addObject();
        p.put("@type", "PropertyValue");
        p.put("name", name);
        p.put("value", JsonLd.s(value));
    }

    private static ObjectNode buildProduct(CardData c, String desc, String h1Title, String cardUrl, String frontImgUrl, String backImgUrl) {
        ObjectNode product = JsonLd.object();
        product.put("@context", "https://schema.org");
        product.put("@type", "Product");
        product.put("@id", cardUrl + "#product");
        product.put("mainEntityOfPage", cardUrl);
        product.put("name", JsonLd.s(h1Title));
        product.putArray("image").add(frontImgUrl).add(backImgUrl);
        product.put("description", JsonLd.s(desc));
        product.put("sku", String.valueOf(c.stableId));

        if (isValid(c.get("Number"))) {
            product.put("mpn", c.get("Number"));
        }
        if (isValid(c.get("Brand"))) {
            ObjectNode brand = product.putObject("brand");
            brand.put("@type", "Brand");
            brand.put("name", c.get("Brand"));
        }
        if (isValid(c.get("Company"))) {
            ObjectNode manufacturer = product.putObject("manufacturer");
            manufacturer.put("@type", "Organization");
            manufacturer.put("name", c.get("Company"));
        }

        if (c.has("Grade") || c.has("Grading Co.")) {
            product.put("itemCondition", "https://schema.org/UsedCondition");
        }

        String color = detectColor(c.get("Variant"));
        if (color != null) {
            product.put("color", color);
        }

        product.put("category", "Sports Trading Cards");
        if (isHolyGrail(c)) {
            product.put("material", "Premium Hobby Parallel");
        }

        boolean isGemMint = false;
        if (c.has("Grade")) {
            String grade = c.get("Grade");
            isGemMint = grade.contains("10") || grade.contains("9.5") || grade.equalsIgnoreCase("Gem Mint") || grade.equalsIgnoreCase("Pristine");
        }
        String conditionUri = isGemMint ? "https://schema.org/NewCondition" : "https://schema.org/UsedCondition";
        String offerPrice = "0";
        String currency = "EUR";
        if (c.estimatedValue != null && c.estimatedValue > 0.0) {
            offerPrice = String.format(Locale.US, "%.2f", c.estimatedValue);
            currency = "USD";
        } else if (c.lastSoldPrice != null && c.lastSoldPrice > 0.0) {
            offerPrice = String.format(Locale.US, "%.2f", c.lastSoldPrice);
            currency = "USD";
        }

        ObjectNode offer = product.putObject("offers");
        offer.put("@type", "Offer");
        offer.put("price", offerPrice);
        offer.put("priceCurrency", currency);
        offer.put("availability", "https://schema.org/InStock");
        offer.put("itemCondition", conditionUri);
        ObjectNode seller = offer.putObject("seller");
        seller.put("@type", "Person");
        seller.put("name", "Andreas Bild");

        ArrayNode props = JsonLd.array();
        if (isValid(c.get("Serial/Print Run"))) {
            addProperty(props, "Serial / Print Run", c.get("Serial/Print Run"));
        } else if (c.has("Serial")) {
            addProperty(props, "Serial Number", c.get("Serial"));
        }
        if (c.has("Pack Odds")) addProperty(props, "Pack Insertion Odds", c.get("Pack Odds"));
        if (c.has("Grade")) addProperty(props, "Grade", c.get("Grade"));
        if (c.has("Grading Co.")) addProperty(props, "Grading Company", c.get("Grading Co."));
        if (c.certNumber != null && !c.certNumber.isBlank()) addProperty(props, "Certification Number", c.certNumber);
        if (c.has("Rookie") && c.get("Rookie").equalsIgnoreCase("Yes")) addProperty(props, "Rookie Card", "Yes");
        if (c.has("Autograph") && c.get("Autograph").equalsIgnoreCase("Yes")) addProperty(props, "Autograph", "Certified Authentic");
        if (c.has("Memorabilia") && c.get("Memorabilia").equalsIgnoreCase("Yes")) addProperty(props, "Memorabilia", "Game-Used / Patch");
        if (c.popTotal != null && c.popTotal > 0) addProperty(props, "PSA Population", String.valueOf(c.popTotal));
        if (c.popHigher != null) addProperty(props, "PSA Higher Grades", String.valueOf(c.popHigher));
        if (c.lastSoldDate != null && !c.lastSoldDate.isBlank()) addProperty(props, "Last Sale Date", c.lastSoldDate);
        if (!props.isEmpty()) {
            product.set("additionalProperty", props);
        }
        return product;
    }

    public static String generateRainbowJsonLd(List<Map<String, Object>> rainbowSets) {
        String pageUrl = BASE_URL + "/rainbows.html";

        ObjectNode doc = JsonLd.object();
        doc.put("@context", "https://schema.org");
        ArrayNode graph = doc.putArray("@graph");

        // 1. CollectionPage Node
        ObjectNode page = graph.addObject();
        page.put("@type", "CollectionPage");
        page.put("@id", pageUrl + "#webpage");
        page.put("url", pageUrl);
        page.put("name", "Parallel Rainbow Tracker & Set Checklists");
        page.put("description", "Tracking the hunt for complete parallel rainbow sets, PMGs, Refractors, and rare 90s basketball card variants in the Juwan Howard private vault.");
        page.put("inLanguage", "en");
        ObjectNode site = page.putObject("isPartOf");
        site.put("@type", "WebSite");
        site.put("name", "Maulmann Private Vault");
        site.put("url", BASE_URL);
        ObjectNode publisher = page.putObject("publisher");
        publisher.put("@type", "Organization");
        publisher.put("name", "Maulmann Private Vault");
        publisher.put("url", BASE_URL);
        ObjectNode about = page.putObject("about");
        about.put("@type", "Person");
        about.put("name", "Juwan Howard");
        about.put("sameAs", "https://en.wikipedia.org/wiki/Juwan_Howard");
        page.putObject("breadcrumb").put("@id", pageUrl + "#breadcrumb");
        page.putObject("mainEntity").put("@id", pageUrl + "#mainlist");

        // 2. BreadcrumbList Node
        List<Map<String, String>> bcItems = List.of(
                Map.of("name", "Home", "link", BASE_URL + "/index.html"),
                Map.of("name", "Rainbow Tracker", "link", pageUrl)
        );
        graph.add(JsonLd.breadcrumb(bcItems, pageUrl + "#breadcrumb"));

        // 3. Main ItemList Node
        ObjectNode mainList = graph.addObject();
        mainList.put("@type", "ItemList");
        mainList.put("@id", pageUrl + "#mainlist");
        mainList.put("name", "Juwan Howard Single-Card Parallel Rainbow Checklists");
        mainList.put("numberOfItems", rainbowSets.size());
        ArrayNode setElements = mainList.putArray("itemListElement");
        for (int i = 0; i < rainbowSets.size(); i++) {
            setElements.add(buildRainbowSet(rainbowSets.get(i), i + 1));
        }

        // 4. FAQPage Node
        ObjectNode faq = graph.addObject();
        faq.put("@type", "FAQPage");
        faq.put("@id", pageUrl + "#faq");
        faq.put("name", "Parallel Rainbow Tracker FAQs");
        ArrayNode questions = faq.putArray("mainEntity");
        addQuestion(questions, "What is a sports card Parallel Rainbow?",
                "A Rainbow in sports card collecting represents acquiring every single parallel color, serial-numbered variant, and 1/1 Masterpiece produced for a specific card set during a release season.");
        addQuestion(questions, "How is parallel rainbow completion progress calculated?",
                "Completion progress is calculated by dividing the count of acquired parallel cards by the total known manufactured parallel variants in that specific card set.");
        addQuestion(questions, "What happens if a parallel card variant is missing from the rainbow?",
                "Unacquired parallel variants are marked as SEEKING and actively tracked on our Juwan Howard Wantlist for future acquisition.");

        return JsonLd.script(JsonLd.LD_JSON_OPEN, doc);
    }

    private static ObjectNode buildRainbowSet(Map<String, Object> set, int position) {
        String name = (String) set.get("name");
        String season = (String) set.get("season");
        String company = (String) set.get("company");
        String brand = (String) set.get("brand");
        String theme = (String) set.get("theme");
        String number = (String) set.get("number");
        int acquiredCount = (int) set.get("acquiredCount");
        int totalCount = (int) set.get("totalCount");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> cards = (List<Map<String, Object>>) set.get("cards");

        ObjectNode listItem = JsonLd.object();
        listItem.put("@type", "ListItem");
        listItem.put("position", position);
        ObjectNode item = listItem.putObject("item");
        item.put("@type", "ItemList");
        item.put("name", JsonLd.s(name));
        item.put("description", "Season: " + JsonLd.s(season)
                + " | Company: " + JsonLd.s(company)
                + " | Brand: " + JsonLd.s(brand)
                + " | Set: " + JsonLd.s(theme)
                + " | Card #: " + JsonLd.s(number)
                + " | Progress: " + acquiredCount + "/" + totalCount + " acquired");
        item.put("numberOfItems", cards.size());
        ArrayNode cardElements = item.putArray("itemListElement");

        for (int j = 0; j < cards.size(); j++) {
            Map<String, Object> card = cards.get(j);
            String variant = (String) card.get("variant");
            String serial = (String) card.get("serial");
            boolean acquired = Boolean.TRUE.equals(card.get("acquired"));
            String url = card.containsKey("url") ? BASE_URL + "/" + card.get("url") : BASE_URL + "/Wantlist.html";
            String imgPath = card.containsKey("imgPath") ? BASE_URL + "/" + card.get("imgPath") : BASE_URL + "/images/logo.png";
            String cardTitle = card.containsKey("title") ? (String) card.get("title") : "Juwan Howard " + season + " " + brand + " " + variant + " #" + number;

            ObjectNode cardItem = cardElements.addObject();
            cardItem.put("@type", "ListItem");
            cardItem.put("position", j + 1);
            ObjectNode artwork = cardItem.putObject("item");
            artwork.putArray("@type").add("VisualArtwork").add("Product");
            artwork.put("name", JsonLd.s(cardTitle));
            artwork.put("description", JsonLd.s(cardTitle) + " (Serial/Print Run: " + JsonLd.s(serial) + ")");
            artwork.put("artMedium", "Sports Trading Card");
            artwork.put("artworkSurface", JsonLd.s(variant));
            artwork.put("category", "Sports Trading Cards");
            ObjectNode brandNode = artwork.putObject("brand");
            brandNode.put("@type", "Brand");
            brandNode.put("name", JsonLd.s(brand));
            ObjectNode manufacturer = artwork.putObject("manufacturer");
            manufacturer.put("@type", "Organization");
            manufacturer.put("name", JsonLd.s(company));
            artwork.put("url", url);
            artwork.put("image", imgPath);
            ObjectNode offer = artwork.putObject("offers");
            offer.put("@type", "Offer");
            offer.put("price", "0.00");
            offer.put("priceCurrency", "USD");
            offer.put("availability", "https://schema.org/" + (acquired ? "InStock" : "OutOfStock"));
            offer.put("description", acquired
                    ? "Acquired parallel variant serially numbered " + JsonLd.s(serial)
                    : "Unacquired target variant (" + JsonLd.s(serial) + ")");
        }
        return listItem;
    }

    private static final Pattern YEAR_PATTERN = Pattern.compile("\\b(19\\d{2}|20\\d{2})\\b");

    private static String extractYear(String season) {
        if (season == null) return null;
        Matcher matcher = YEAR_PATTERN.matcher(season);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    private static String detectColor(String variant) {
        if (!isValid(variant)) return null;
        String lower = variant.toLowerCase();
        if (lower.contains("ruby")) return "Ruby";
        if (lower.contains("gold")) return "Gold";
        if (lower.contains("emerald")) return "Emerald";
        if (lower.contains("red")) return "Red";
        if (lower.contains("blue")) return "Blue";
        if (lower.contains("green")) return "Green";
        if (lower.contains("purple")) return "Purple";
        if (lower.contains("orange")) return "Orange";
        if (lower.contains("black")) return "Black";
        if (lower.contains("silver")) return "Silver";
        if (lower.contains("bronze")) return "Bronze";
        if (lower.contains("platinum")) return "Platinum";
        if (lower.contains("pink")) return "Pink";
        if (lower.contains("yellow")) return "Yellow";
        if (lower.contains("teal")) return "Teal";
        return null;
    }

    private static String detectArtworkSurface(CardData c) {
        String variant = c.get("Variant").toLowerCase();
        String company = c.get("Company").toLowerCase();
        String brand = c.get("Brand").toLowerCase();
        String theme = c.get("Theme").toLowerCase();

        if (variant.contains("refractor") || theme.contains("refractor") || brand.contains("chrome") || company.contains("topps chrome")) {
            return "Chromium / Refractor Foil";
        }
        if (variant.contains("pmg") || variant.contains("precious metal") || theme.contains("precious metal")) {
            return "Precious Metal Foil";
        }
        if (variant.contains("holo") || theme.contains("holo") || variant.contains("hologram") || theme.contains("hologram")) {
            return "Holographic Foil";
        }
        if (variant.contains("gold") || variant.contains("platinum") || variant.contains("silver") || variant.contains("ruby") || variant.contains("emerald") || variant.contains("diamond") || variant.contains("flawless")) {
            return "Foil Stamp / Metallic Alloy Finish";
        }
        if (brand.contains("finest") || brand.contains("spectra") || brand.contains("prizm") || brand.contains("select") || brand.contains("optic")) {
            return "Chromium Stock";
        }
        return "Premium Trading Card Stock";
    }

    private static boolean isHolyGrail(CardData c) {
        String theme = c.get("Theme").toLowerCase();
        String variant = c.get("Variant").toLowerCase();
        return theme.contains("precious metal gems") || theme.contains("ruby") || theme.contains("flawless") ||
                variant.contains("precious metal gems") || variant.contains("pmg") || variant.contains("ruby") ||
                variant.contains("masterpiece") || variant.contains("1/1") || variant.contains("flawless");
    }

    private static boolean isValid(String str) {
        return CardUtils.isValidForSchema(str);
    }

    private static String formatMulti(String val) {
        return CardUtils.formatMulti(val);
    }
}
