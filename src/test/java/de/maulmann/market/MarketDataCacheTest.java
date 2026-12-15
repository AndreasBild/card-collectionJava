package de.maulmann.market;


import static org.junit.jupiter.api.Assertions.*;

import de.maulmann.model.MarketDataEntry;
import de.maulmann.model.PopReport;
import de.maulmann.model.PricePoint;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("MarketDataCache Storage & Lookup Tests")
class MarketDataCacheTest {

    @Test
    @DisplayName("Should store, retrieve, save, and reload market cache entries")
    void testCacheSaveAndLoad(@TempDir Path tempDir) throws IOException {
        Path cacheFile = tempDir.resolve("market-cache.json");

        MarketDataCache cache = new MarketDataCache();
        assertEquals(0, cache.size());

        PopReport pop = new PopReport("PSA", "10", 14, 0, "26215655", "https://www.psacard.com/cert/26215655");
        MarketDataEntry entry = MarketDataEntry.builder()
                .certNumber("26215655")
                .lastQueried("2026-08-24T10:00:00Z")
                .popReport(pop)
                .estimatedValue(185.00)
                .lastSoldPrice(175.00)
                .lastSoldDate("2025-11")
                .priceHistory(List.of(new PricePoint("2025-11", 175.00, "eBay Sold", "PSA 10")))
                .build();

        cache.put("1995-topps-finest-m20-card830", entry);
        assertEquals(1, cache.size());
        assertTrue(cache.contains("1995-topps-finest-m20-card830"));
        assertTrue(cache.containsCert("26215655"));

        // Save to disk
        cache.save(cacheFile);
        assertTrue(Files.exists(cacheFile));

        // Reload from disk
        MarketDataCache reloaded = MarketDataCache.load(cacheFile);
        assertEquals(1, reloaded.size());
        assertTrue(reloaded.get("1995-topps-finest-m20-card830").isPresent());
        assertTrue(reloaded.getByCert("26215655").isPresent());

        MarketDataEntry retrieved = reloaded.get("1995-topps-finest-m20-card830").get();
        assertEquals("26215655", retrieved.certNumber());
        assertEquals(185.00, retrieved.estimatedValue());
        assertEquals(1, retrieved.priceHistory().size());
        assertNotNull(retrieved.popReport());
        assertEquals(14, retrieved.popReport().totalGraded());
        assertEquals(0, retrieved.popReport().popHigher());
    }

    @Test
    @DisplayName("Should save atomically, keep a .bak of the previous version and leave no .tmp")
    void testAtomicSaveKeepsBackup(@TempDir Path tempDir) throws IOException {
        Path cacheFile = tempDir.resolve("market-cache.json");
        MarketDataCache cache = new MarketDataCache();
        cache.put("card-a", MarketDataEntry.builder().estimatedValue(10.0).build());
        cache.save(cacheFile);
        assertFalse(Files.exists(tempDir.resolve("market-cache.json.bak")));

        cache.put("card-b", MarketDataEntry.builder().estimatedValue(20.0).build());
        cache.save(cacheFile);

        assertFalse(Files.exists(tempDir.resolve("market-cache.json.tmp")));
        assertEquals(1, MarketDataCache.load(tempDir.resolve("market-cache.json.bak")).size());
        assertEquals(2, MarketDataCache.load(cacheFile).size());
    }

    @Test
    @DisplayName("Should preserve an unreadable cache file as .corrupt instead of losing it")
    void testCorruptCacheIsPreserved(@TempDir Path tempDir) throws IOException {
        Path cacheFile = tempDir.resolve("market-cache.json");
        Files.writeString(cacheFile, "{ not valid json");

        assertEquals(0, MarketDataCache.load(cacheFile).size());
        assertEquals("{ not valid json", Files.readString(tempDir.resolve("market-cache.json.corrupt")));
    }

    @Test
    @DisplayName("Should handle missing file gracefully when loading")
    void testLoadMissingFile(@TempDir Path tempDir) {
        Path missing = tempDir.resolve("non-existent-cache.json");
        MarketDataCache cache = MarketDataCache.load(missing);
        assertNotNull(cache);
        assertEquals(0, cache.size());
    }

    @Test
    @DisplayName("Should correctly identify stale and fresh cache entries based on TTL")
    void testIsStale() {
        MarketDataCache cache = new MarketDataCache();

        // Non-existent card is always considered stale
        assertTrue(cache.isStale("non-existent", 30));

        // Fresh entry (queried today)
        MarketDataEntry fresh = MarketDataEntry.builder()
                .lastQueried(java.time.Instant.now().toString())
                .build();
        cache.put("card-fresh", fresh);
        assertFalse(cache.isStale("card-fresh", 30));

        // Old entry (queried 60 days ago)
        MarketDataEntry old = MarketDataEntry.builder()
                .lastQueried(java.time.Instant.now().minus(java.time.Duration.ofDays(60)).toString())
                .build();
        cache.put("card-old", old);
        assertTrue(cache.isStale("card-old", 30));
        assertFalse(cache.isStale("card-old", 90));
    }
}
