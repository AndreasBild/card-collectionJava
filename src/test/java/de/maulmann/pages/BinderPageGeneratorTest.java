package de.maulmann.pages;


import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.maulmann.core.TimestampTracker;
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
