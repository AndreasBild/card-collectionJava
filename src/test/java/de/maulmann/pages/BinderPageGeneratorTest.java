package de.maulmann.pages;


import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.maulmann.core.TimestampTracker;
import de.maulmann.model.CardData;
import de.maulmann.model.CardJson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("BinderPageGenerator Tests")
class BinderPageGeneratorTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    @DisplayName("binder.html renders only page 1 (9 slots) with explicit dimensions and writes full binder-data.json")
    void generatesSlimSsrBinderAndFullJsonData(@TempDir Path tempDir) throws Exception {
        List<CardJson> cards = List.of(
                card("1", "Base"),
                card("2", "Refractor"),
                card("3", "Gold"),
                card("4", "Silver"),
                card("5", "Blue"),
                card("6", "Green"),
                card("7", "Red"),
                card("8", "Purple"),
                card("9", "Orange"),
                card("10", "Masterpiece 1/1"),
                card("11", "Platinum"));

        String outDir = tempDir.toString() + "/";
        TimestampTracker tracker = new TimestampTracker(tempDir.resolve("timestamps.properties").toString());

        BinderPageGenerator.buildBinderPage(cards, tracker, outDir);

        Path binderHtmlPath = tempDir.resolve("binder.html");
        Path binderDataPath = tempDir.resolve("binder-data.json");
        assertTrue(Files.exists(binderHtmlPath), "binder.html must be generated");
        assertTrue(Files.exists(binderDataPath), "binder-data.json must be generated");

        Document doc = Jsoup.parse(Files.readString(binderHtmlPath));
        Elements slots = doc.select(".pocket-slot");
        assertEquals(9, slots.size(), "binder.html must server-render only page 1 (9 slots)");

        Elements imgs = doc.select("img");
        assertEquals(18, imgs.size(), "9 cards x 2 faces = 18 initial img elements");
        for (Element img : imgs) {
            assertFalse(img.attr("width").isBlank(), "every binder img must define width");
            assertFalse(img.attr("height").isBlank(), "every binder img must define height");
        }

        Elements pageOptions = doc.select("#pageSelect option");
        assertEquals(2, pageOptions.size(), "11 cards require 2 binder pages");

        JsonNode dataArray = MAPPER.readTree(Files.readString(binderDataPath));
        assertTrue(dataArray.isArray());
        assertEquals(11, dataArray.size(), "binder-data.json must include all 11 cards");
    }

    @Test
    @DisplayName("Missing scans render placeholders in binder.html and empty URLs in binder-data.json")
    void testMissingScansRenderPlaceholdersAndEmptyJsonUrls(@TempDir Path tempDir) throws Exception {
        CardJson card1 = card("101", "Base");
        CardJson card2 = card("102", "Refractor");
        List<CardJson> cards = List.of(card1, card2);

        CardData cd1 = CardPageGenerator.computeCardData(card1);
        String rawImageBase1 = cd1.filenameBase.contains("-")
                ? cd1.filenameBase.substring(0, cd1.filenameBase.lastIndexOf("-"))
                : cd1.filenameBase;
        String resolvedBase1 = CardPageGenerator.resolveDiskImageBase(cd1.seasonFolder, rawImageBase1, cd1);

        Path imagesDir = tempDir.resolve("images").resolve(cd1.seasonFolder);
        Files.createDirectories(imagesDir);
        Files.write(imagesDir.resolve(resolvedBase1 + "-front-400w.avif"), new byte[] {0});

        String outDir = tempDir.toString() + "/";
        TimestampTracker tracker = new TimestampTracker(tempDir.resolve("timestamps.properties").toString());
        BinderPageGenerator.buildBinderPage(cards, tracker, outDir);

        Document doc = Jsoup.parse(Files.readString(tempDir.resolve("binder.html")));
        assertEquals(1, doc.select("img").size(), "only card 1 front should render an <img>");
        assertEquals(3, doc.select(".pocket-scan-placeholder").size(), "card 1 back and card 2 front/back should render placeholders");

        JsonNode dataArray = MAPPER.readTree(Files.readString(tempDir.resolve("binder-data.json")));
        assertEquals(2, dataArray.size());
        assertFalse(dataArray.get(0).get("f").asText().isEmpty(), "card 1 front URL must be populated");
        assertEquals("", dataArray.get(0).get("k").asText(), "card 1 back URL must be empty");
        assertEquals("", dataArray.get(1).get("f").asText(), "card 2 front URL must be empty");
        assertEquals("", dataArray.get(1).get("k").asText(), "card 2 back URL must be empty");
    }

    private static CardJson card(String num, String variant) {
        return CardJson.builder()
                .player("Juwan Howard")
                .season("1997-98")
                .company("Fleer")
                .brand("Metal Universe")
                .variant(variant)
                .cardNumber(num)
                .build();
    }
}
