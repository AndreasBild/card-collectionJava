package de.maulmann.seo;

import de.maulmann.seo.CardSchemaGenerator.CachedRatingData;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Immutable snapshot of the persisted card ratings ({@code output/rating-cache.properties}).
 *
 * <p>Why immutable: the cache is read for every card on the render hot path from many threads. A snapshot that
 * is swapped atomically (see {@link CardSchemaGenerator}) needs no locking for reads, cannot be observed
 * half-loaded, and every {@code count:sum} entry is parsed exactly once at load time instead of on each lookup.
 *
 * <p>Lookup semantics are intentionally identical to the previous {@code Properties}-based implementation: the
 * stable ID is tried first and the file name is only used when there is <em>no entry at all</em> for the stable ID.
 * A present-but-invalid entry (malformed, zero count, negative or non-finite sum) resolves to {@link #NONE} and
 * does not fall through to the file name.
 */
final class RatingCache {

    private static final Logger log = LoggerFactory.getLogger(RatingCache.class);

    /** Result for cards without a usable rating. */
    static final CachedRatingData NONE = new CachedRatingData(0, 0.0, 0.0, 0.0);

    private static final RatingCache EMPTY = new RatingCache(Map.of());

    private final Map<String, CachedRatingData> entries;

    private RatingCache(Map<String, CachedRatingData> entries) {
        this.entries = entries;
    }

    static RatingCache empty() {
        return EMPTY;
    }

    /** Loads a snapshot from disk; a missing or unreadable file yields an empty cache (never throws). */
    static RatingCache load(Path file) {
        if (!Files.exists(file)) {
            return EMPTY;
        }
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            props.load(in);
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Could not load rating cache {}: {}", file, e.getMessage());
            return EMPTY;
        }
        Map<String, String> raw = new HashMap<>(props.size() * 2);
        for (String key : props.stringPropertyNames()) {
            raw.put(key, props.getProperty(key));
        }
        return ofRaw(raw);
    }

    /** Builds a snapshot from raw {@code "count:sum"} values. */
    static RatingCache ofRaw(Map<String, String> raw) {
        Map<String, CachedRatingData> parsed = new HashMap<>(raw.size() * 2);
        raw.forEach((key, value) -> parsed.put(key, parse(key, value)));
        return new RatingCache(Map.copyOf(parsed));
    }

    /** Returns a new snapshot with one raw entry added or replaced; this instance is unchanged. */
    RatingCache with(String key, String rawValue) {
        Map<String, CachedRatingData> copy = new HashMap<>(entries);
        copy.put(key, parse(key, rawValue));
        return new RatingCache(Map.copyOf(copy));
    }

    /** Resolves the rating for a card; see class Javadoc for the exact fallback rules. */
    CachedRatingData lookup(String stableId, String filename) {
        CachedRatingData hit = stableId != null ? entries.get(stableId) : null;
        if (hit == null && filename != null) {
            hit = entries.get(filename);
        }
        return hit != null ? hit : NONE;
    }

    int size() {
        return entries.size();
    }

    private static CachedRatingData parse(String key, String value) {
        if (value == null) {
            return NONE;
        }
        String[] parts = value.split(":", 2);
        if (parts.length != 2) {
            return NONE;
        }
        try {
            long count = Long.parseLong(parts[0]);
            double sum = Double.parseDouble(parts[1]);
            if (count > 0 && sum >= 0 && Double.isFinite(sum)) {
                double avg = sum / count;
                double pct = Math.min(100.0, (avg / 5.0) * 100.0);
                return new CachedRatingData(count, sum, avg, pct);
            }
        } catch (NumberFormatException e) {
            log.debug("Malformed rating cache entry for '{}': '{}'", key, value);
        }
        return NONE;
    }
}
