package de.maulmann.seo;

import static org.junit.jupiter.api.Assertions.*;

import de.maulmann.seo.CardSchemaGenerator.CachedRatingData;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("RatingCache immutable snapshot")
class RatingCacheTest {

    @Test
    @DisplayName("parses count:sum once and derives average and percentage")
    void parsesValidEntry() {
        RatingCache cache = RatingCache.ofRaw(Map.of("abc12345", "10:48.0"));
        CachedRatingData data = cache.lookup("abc12345", null);
        assertEquals(10, data.ratingCount());
        assertEquals(48.0, data.ratingSum(), 1e-9);
        assertEquals(4.8, data.average(), 1e-9);
        assertEquals(96.0, data.percentage(), 1e-9);
    }

    @Test
    @DisplayName("percentage is capped at 100")
    void percentageCapped() {
        assertEquals(100.0, RatingCache.ofRaw(Map.of("k", "1:9")).lookup("k", null).percentage(), 1e-9);
    }

    @Test
    @DisplayName("falls back to filename only when there is no stable-id entry at all")
    void filenameFallback() {
        RatingCache cache = RatingCache.ofRaw(Map.of("card.html", "2:8.0"));
        assertEquals(2, cache.lookup("missing-id", "card.html").ratingCount());
        assertSame(RatingCache.NONE, cache.lookup("missing-id", "other.html"));
        assertSame(RatingCache.NONE, cache.lookup(null, null));
    }

    @Test
    @DisplayName("an invalid stable-id entry does NOT fall through to the filename (legacy semantics)")
    void invalidEntryDoesNotFallThrough() {
        RatingCache cache = RatingCache.ofRaw(Map.of("id", "garbage", "card.html", "2:8.0"));
        assertSame(RatingCache.NONE, cache.lookup("id", "card.html"));
    }

    @Test
    @DisplayName("rejects malformed, zero-count, negative and non-finite entries")
    void rejectsInvalidEntries() {
        RatingCache cache = RatingCache.ofRaw(Map.of(
                "noColon", "5",
                "nan", "5:NaN",
                "inf", "5:Infinity",
                "zero", "0:3.0",
                "neg", "3:-1.0",
                "text", "x:y"));
        for (String key : new String[] {"noColon", "nan", "inf", "zero", "neg", "text"}) {
            assertSame(RatingCache.NONE, cache.lookup(key, null), key);
        }
    }

    @Test
    @DisplayName("with() returns a new snapshot and leaves the original untouched")
    void withIsCopyOnWrite() {
        RatingCache original = RatingCache.empty();
        RatingCache updated = original.with("k", "3:12.0");
        assertSame(RatingCache.NONE, original.lookup("k", null));
        assertEquals(3, updated.lookup("k", null).ratingCount());
        assertEquals(0, original.size());
        assertEquals(1, updated.size());
    }

    @Test
    @DisplayName("load() reads a properties file and returns empty for missing or unreadable input")
    void loadFromDisk(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("rating-cache.properties");
        Files.writeString(file, "a1b2c3d4=7:31.5\nbroken=oops\n");
        RatingCache cache = RatingCache.load(file);
        assertEquals(7, cache.lookup("a1b2c3d4", null).ratingCount());
        assertSame(RatingCache.NONE, cache.lookup("broken", null));

        assertEquals(0, RatingCache.load(dir.resolve("does-not-exist.properties")).size());
    }
}
