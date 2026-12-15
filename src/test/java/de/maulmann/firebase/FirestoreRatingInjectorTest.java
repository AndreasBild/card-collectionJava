package de.maulmann.firebase;


import static org.junit.jupiter.api.Assertions.*;

import de.maulmann.model.CardData;
import de.maulmann.model.CardJson;
import de.maulmann.seo.CardSchemaGenerator;
import java.util.HashMap;
import java.util.Map;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

class FirestoreRatingInjectorTest {

    @Test
    void testInjectRatingActivatesScriptWhenRatingsExist() {
        String html = "<html><body>" +
                "<div data-card-id=\"card123\"></div>" +
                "<script id=\"product-schema-template\" type=\"application/json\">{\"@type\":\"Product\"}</script>" +
                "</body></html>";
        Document doc = Jsoup.parse(html);

        Map<String, Map<String, Object>> firestoreData = new HashMap<>();
        Map<String, Object> cardData = new HashMap<>();
        cardData.put("ratingCount", 5L);
        cardData.put("ratingSum", 24.5);
        firestoreData.put("card123", cardData);

        boolean modified = FirestoreRatingInjector.processDocument(doc, "test.html", firestoreData);

        assertTrue(modified);
        assertNull(doc.selectFirst("script#product-schema-template"));
        assertNotNull(doc.selectFirst("script[type='application/ld+json']"));
        assertTrue(doc.html().contains("AggregateRating"));
        assertTrue(doc.html().contains("4.9"));
    }

    @Test
    void testInjectRatingIntoGeneratedActiveProductBlock() throws Exception {
        // Real generator output (no cached rating => inert template), then the page is assembled like the
        // card template does: head JSON-LD, prefetch link, speculationrules.
        CardJson json = CardJson.builder()
                .player("Juwan Howard")
                .season("1997-98")
                .brand("Fleer Metal Universe")
                .cardNumber("33")
                .build();
        CardData card = new CardData(json, "card123");
        card.seasonFolder = "1997-98";
        card.filename = "x.html";
        CardSchemaGenerator.clearRatingCache();
        String ld = CardSchemaGenerator.generateJsonLd(card, "d", "t", "Juwan-Howard-Collection.html", "x", "");
        Document doc = Jsoup.parse("<html><head>" + ld + "<link rel=\"prefetch\" href=\"n.html\"></head>"
                + "<body><div data-card-id=\"card123\"></div></body></html>");

        Map<String, Map<String, Object>> firestoreData = new HashMap<>();
        Map<String, Object> cardData = new HashMap<>();
        cardData.put("ratingCount", 10L);
        cardData.put("ratingSum", 48.0);
        firestoreData.put("card123", cardData);

        assertTrue(FirestoreRatingInjector.processDocument(doc, "x.html", firestoreData));

        assertNull(doc.selectFirst("script#product-schema-template"));
        var product = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(doc.select("script[type=application/ld+json]").last().html());
        assertEquals("Product", product.get("@type").asText());
        assertEquals(4.8, product.get("aggregateRating").get("ratingValue").asDouble(), 1e-9);
        assertEquals(10, product.get("aggregateRating").get("reviewCount").asInt());
        assertEquals(1, doc.select("link[rel=prefetch]").size(), "following markup must be untouched");
    }

    @Test
    void testInjectRatingDoesNotDuplicateExistingAggregateRating() {
        String html = "<html><body><div data-card-id=\"c1\"></div>"
                + "<script type=\"application/ld+json\">{\"@type\":\"Product\",\"aggregateRating\":{\"ratingValue\":3.0}}</script>"
                + "</body></html>";
        Document doc = Jsoup.parse(html);
        Map<String, Map<String, Object>> firestoreData = new HashMap<>();
        Map<String, Object> cardData = new HashMap<>();
        cardData.put("ratingCount", 4L);
        cardData.put("ratingSum", 20.0);
        firestoreData.put("c1", cardData);

        FirestoreRatingInjector.processDocument(doc, "c1.html", firestoreData);

        assertEquals(1, doc.html().split("aggregateRating", -1).length - 1, "must not inject a second rating");
    }

    @Test
    void testInjectRatingRemovesTemplateWhenNoRatingFound() {
        String html = "<html><body>" +
                "<div data-card-id=\"card999\"></div>" +
                "<script id=\"product-schema-template\" type=\"application/json\">{\"@type\":\"Product\"}</script>" +
                "</body></html>";
        Document doc = Jsoup.parse(html);

        Map<String, Map<String, Object>> firestoreData = new HashMap<>();

        boolean modified = FirestoreRatingInjector.processDocument(doc, "test.html", firestoreData);

        assertTrue(modified);
        assertNull(doc.selectFirst("script#product-schema-template"));
        assertNull(doc.selectFirst("script[type='application/ld+json']"));
    }
}
