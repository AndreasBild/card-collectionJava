package de.maulmann.pages;


import static org.junit.jupiter.api.Assertions.*;

import de.maulmann.core.CardUtils;
import de.maulmann.model.CardData;
import de.maulmann.model.CardIndex;
import de.maulmann.model.CardJson;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CardPageModel")
class CardPageModelTest {

    private static CardData card(CardJson.Builder b, String id) {
        CardData c = new CardData(b.build(), id);
        c.seasonFolder = "1997-98";
        c.filename = "x-" + id + ".html";
        return c;
    }

    private static CardJson.Builder base() {
        return CardJson.builder()
                .player("Juwan Howard")
                .season("1997-98")
                .company("Fleer")
                .brand("Metal Universe")
                .variant("Base")
                .cardNumber("33");
    }

    private static Map<String, Object> model(CardData c, String overviewPage) {
        CardIndex index = new CardIndex(java.util.List.of(c));
        return CardPageModel.build(c, null, null, index, overviewPage, Set.of());
    }

    @Test
    @DisplayName("collection name and nav id follow the overview page, defaulting to the main collection")
    void collectionMapping() {
        assertEquals("Flawless", CardPageModel.Collection.of("Flawless.html").name());
        assertEquals("baseball", CardPageModel.Collection.of("Baseball.html").navId());
        assertEquals("Panini", CardPageModel.Collection.of("Panini.html").name());
        assertEquals("wantlist", CardPageModel.Collection.of("Wantlist.html").navId());
        assertEquals("Collection", CardPageModel.Collection.of("Juwan-Howard-Collection.html").name());
        assertEquals("collection", CardPageModel.Collection.of(null).navId());
    }

    @Test
    @DisplayName("serial display prefers the combined attribute, then serial / print run, then a dash")
    void serialDisplay() {
        assertEquals("—", CardPageModel.serialDisplay(card(base(), "1")));
        assertTrue(CardPageModel.serialDisplay(card(base().serialNumber("12").printRun(99), "2")).contains("12"));
    }

    @Test
    @DisplayName("hasAnyPricing is false without data and true as soon as one price exists")
    void hasAnyPricing() {
        assertFalse(CardPageModel.hasAnyPricing(card(base(), "3")));
        assertTrue(CardPageModel.hasAnyPricing(card(base().purchasePrice(12.5), "3a")));
        assertTrue(CardPageModel.hasAnyPricing(card(base().estimatedValue(40.0), "3b")));
        assertTrue(CardPageModel.hasAnyPricing(card(base().lastSoldPrice(9.0), "3c")));
        assertFalse(
                CardPageModel.hasAnyPricing(card(base().purchasePrice(0.0), "3d")),
                "a zero price is not pricing information");
    }

    @Test
    @DisplayName("fullCardUrl is the canonical season/filename URL")
    void fullCardUrl() {
        CardData c = card(base(), "4");
        assertEquals(CardUtils.BASE_URL + "/cards/1997-98/" + c.filename, CardPageModel.fullCardUrl(c));
    }

    @Test
    @DisplayName("the model has the keys the card-detail template depends on")
    void modelHasTemplateKeys() {
        Map<String, Object> m = model(card(base(), "5"), "Juwan-Howard-Collection.html");
        for (String key : new String[] {
            "cardId", "headHtml", "jsonLd", "topNavHtml", "breadcrumbHtml", "footerHtml", "h1Title",
            "frontImgPath", "backImgPath", "player", "season", "serialDisplay", "grading", "hobbyTrivia",
            "sameBrandCards", "relatedCards", "externalLinks", "firebaseConfig", "fullCardUrl", "bbCode",
            "markdownCode", "sparklineSvg", "hasPricing", "growthPctFormatted", "hasPopReport", "isOneOfOne",
            "initialRatingCount", "eraTitle", "overviewPage"}) {
            assertTrue(m.containsKey(key), "missing model key: " + key);
        }
    }

    @Test
    @DisplayName("missing optional attributes render as a dash instead of null; prev/next links may be null")
    void nullSafety() {
        CardData sparse = card(CardJson.builder().player("Juwan Howard").season("1997-98"), "6");
        Map<String, Object> m = model(sparse, "Juwan-Howard-Collection.html");

        assertEquals("-", m.get("brand"));
        assertEquals("-", m.get("variant"));
        assertEquals("", m.get("certNumber"));
        assertNull(m.get("prevLink"));
        assertNull(m.get("nextLink"));
    }

    @Test
    @DisplayName("prev and next links point to the neighbouring cards' season folders")
    void prevNextLinks() {
        CardData c = card(base(), "7");
        CardData prev = card(base(), "8");
        CardData next = card(base(), "9");
        CardIndex index = new CardIndex(java.util.List.of(prev, c, next));

        Map<String, Object> m = CardPageModel.build(c, prev, next, index, "Juwan-Howard-Collection.html", Set.of());

        assertEquals("../1997-98/" + prev.filename, m.get("prevLink"));
        assertEquals("../1997-98/" + next.filename, m.get("nextLink"));
    }

    @Test
    @DisplayName("share snippets embed the canonical card URL and the absolute front image URL")
    void sharingSnippets() {
        CardData c = card(base(), "10");
        Map<String, Object> m = model(c, "Juwan-Howard-Collection.html");
        String url = CardPageModel.fullCardUrl(c);

        assertEquals(url, m.get("fullCardUrl"));
        assertTrue(((String) m.get("bbCode")).startsWith("[url=" + url + "][img]" + CardUtils.BASE_URL + "/images/"));
        assertTrue(((String) m.get("markdownCode")).endsWith("](" + url + ")"));
        assertFalse(((String) m.get("fullImageUrl")).contains("../"), "image URL must be absolute");
    }
}
