package de.maulmann;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.Map;

/** Builds the JSON-LD for the rainbow tracker page (collection page, breadcrumb, set lists, FAQ). */
final class RainbowSchema {

    private static final String BASE_URL = CardUtils.BASE_URL;

    private RainbowSchema() {}

    static String generate(List<Map<String, Object>> rainbowSets) {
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
        JsonLd.addQuestion(questions, "What is a sports card Parallel Rainbow?",
                "A Rainbow in sports card collecting represents acquiring every single parallel color, serial-numbered variant, and 1/1 Masterpiece produced for a specific card set during a release season.");
        JsonLd.addQuestion(questions, "How is parallel rainbow completion progress calculated?",
                "Completion progress is calculated by dividing the count of acquired parallel cards by the total known manufactured parallel variants in that specific card set.");
        JsonLd.addQuestion(questions, "What happens if a parallel card variant is missing from the rainbow?",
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
}
