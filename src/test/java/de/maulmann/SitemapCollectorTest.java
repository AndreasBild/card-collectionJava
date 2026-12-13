package de.maulmann;

import static org.junit.jupiter.api.Assertions.*;

import de.maulmann.SitemapGenerator.SitemapUrlEntry;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("SitemapCollector (in-memory card path)")
class SitemapCollectorTest {

    private static final String TODAY = "2026-01-02";

    @TempDir
    Path tempDir;

    @BeforeEach
    @AfterEach
    void clearTracker() {
        // The tracker is static state shared with other tests; the in-memory path must work without one.
        SitemapGenerator.setTimestampTracker(null);
    }

    private static CardData card(String id, String season, String variant, Integer printRun) {
        CardJson json = CardJson.builder()
                .player("Juwan Howard")
                .season(season)
                .brand("Fleer Metal Universe")
                .company("Fleer")
                .variant(variant)
                .cardNumber(id)
                .printRun(printRun)
                .build();
        return new CardData(json, id);
    }

    @Test
    @DisplayName("a plain card goes into its season group as yearly / 0.5 with front and back scans")
    void plainCardGoesIntoGroup() {
        SitemapCollector collector = new SitemapCollector(tempDir, TODAY);
        CardData c = card("11", "1997-98", "Base", null);

        collector.collectCard(c);

        assertTrue(collector.highlightEntries().isEmpty());
        List<SitemapUrlEntry> group = collector.cardGroupEntries().get("1997-98");
        assertEquals(1, group.size());
        SitemapUrlEntry entry = group.get(0);
        assertEquals("yearly", entry.changeFreq());
        assertEquals("0.5", entry.priority());
        assertEquals(TODAY, entry.lastModDate(), "no tracker => today's date");
        assertEquals(CardUtils.BASE_URL + "/" + c.fullRelativePath, entry.loc());
        assertEquals(2, entry.images().size());
        assertTrue(entry.images().get(0).loc().endsWith("-front.avif"));
        assertTrue(entry.images().get(1).loc().endsWith("-back.avif"));
        assertEquals(2, collector.imagesAdded());
    }

    @Test
    @DisplayName("a 1/1 card is a highlight: weekly / 0.9, and it is not duplicated into the group sitemap")
    void oneOfOneIsHighlight() {
        SitemapCollector collector = new SitemapCollector(tempDir, TODAY);

        collector.collectCard(card("22", "1997-98", "Superfractor 1/1", 1));

        assertEquals(1, collector.highlightEntries().size());
        assertEquals("weekly", collector.highlightEntries().get(0).changeFreq());
        assertEquals("0.9", collector.highlightEntries().get(0).priority());
        assertTrue(collector.cardGroupEntries().isEmpty());
    }

    @Test
    @DisplayName("every card also lands in the HTML-sitemap season group, keyed by season folder")
    void htmlSitemapLinks() {
        SitemapCollector collector = new SitemapCollector(tempDir, TODAY);
        CardData c = card("33", "1998-99", "Base", null);

        collector.collectCard(c);
        collector.collectCard(card("34", "1998-99", "Base", null));
        collector.collectCard(card("35", "1999-00", "Base", null));

        assertEquals(2, collector.seasonGroups().get("1998-99").size());
        assertEquals(1, collector.seasonGroups().get("1999-00").size());
        Map<String, String> link = collector.seasonGroups().get("1998-99").get(0);
        assertEquals(c.fullRelativePath, link.get("url"));
        assertEquals("Juwan Howard", link.get("player"));
        assertEquals("Fleer", link.get("company"));
    }

    @Test
    @DisplayName("groups come out sorted by name and entries keep their insertion order")
    void deterministicOrdering() {
        SitemapCollector collector = new SitemapCollector(tempDir, TODAY);
        collector.collectCard(card("1", "2001-02", "Base", null));
        collector.collectCard(card("2", "1994-95", "Base", null));
        collector.collectCard(card("3", "1994-95", "Gold", null));

        assertEquals(List.of("1994-95", "2001-02"), List.copyOf(collector.cardGroupEntries().keySet()));
        List<SitemapUrlEntry> first = collector.cardGroupEntries().get("1994-95");
        assertTrue(first.get(0).relativePath().contains("-2"), first.get(0).relativePath());
    }

    @Test
    @DisplayName("an empty or missing output directory yields no core pages and no failure")
    void missingOutputDirectory() throws Exception {
        SitemapCollector collector = new SitemapCollector(tempDir.resolve("does-not-exist"), TODAY);

        collector.collectCorePages();
        collector.collectCardsFromDisk();

        assertTrue(collector.mainEntries().isEmpty());
        assertTrue(collector.cardGroupEntries().isEmpty());
        assertEquals(0, collector.imagesAdded());
    }
}
