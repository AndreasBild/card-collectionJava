package de.maulmann.market;


import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.maulmann.model.BeckettValueEntry;
import de.maulmann.model.CardData;
import de.maulmann.model.CardJson;
import de.maulmann.model.MarketDataEntry;
import de.maulmann.model.ValuationOverride;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Unified service for loading and deserializing Card JSON datasets.
 * Supports transparent build-time market data overlay from MarketDataCache.
 */
public class CardDataLoader {

    private static final Logger log = LoggerFactory.getLogger(CardDataLoader.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Map<String, List<CardJson>> RAW_CARDS_CACHE = new ConcurrentHashMap<>();

    public static void clearRawCardsCache() {
        RAW_CARDS_CACHE.clear();
    }

    public static List<CardJson> loadCardsFromJson(String jsonPath) {
        return loadCardsFromJson(jsonPath, MarketDataCache.loadDefault(), BeckettValueCache.loadDefault(), ValuationOverridesLoader.loadDefault());
    }

    public static List<CardJson> loadCardsFromJson(String jsonPath, MarketDataCache marketCache) {
        return loadCardsFromJson(jsonPath, marketCache, BeckettValueCache.loadDefault(), ValuationOverridesLoader.loadDefault());
    }

    public static List<CardJson> loadCardsFromJson(String jsonPath, MarketDataCache marketCache, BeckettValueCache beckettCache) {
        return loadCardsFromJson(jsonPath, marketCache, beckettCache, ValuationOverridesLoader.loadDefault());
    }

    public static List<CardJson> loadCardsFromJson(
            String jsonPath,
            MarketDataCache marketCache,
            BeckettValueCache beckettCache,
            ValuationOverridesLoader overridesLoader
    ) {
        List<CardJson> rawCards = loadRawCards(jsonPath);
        return rawCards.stream().map(c -> {
            CardJson enriched = c;
            if (marketCache != null && marketCache.size() > 0) {
                Optional<MarketDataEntry> match = marketCache.findMatch(enriched.id(), enriched.certNumber());
                if (match.isPresent()) {
                    enriched = enriched.enrichWith(match.get());
                }
            }
            if (beckettCache != null && beckettCache.size() > 0) {
                Optional<BeckettValueEntry> bvMatch = beckettCache.get(enriched.id());
                if (bvMatch.isPresent()) {
                    enriched = enriched.enrichWith(bvMatch.get());
                }
            }
            if (overridesLoader != null && overridesLoader.size() > 0) {
                Optional<ValuationOverride> ovMatch = overridesLoader.getOverride(enriched.id());
                if (ovMatch.isPresent()) {
                    enriched = enriched.enrichWith(ovMatch.get());
                }
            }
            return enriched;
        }).toList();
    }

    public static List<CardData> loadCards(Path path) {
        List<CardJson> jsonList = loadCardsFromJson(path.toString());
        return jsonList.stream().map(CardData::new).toList();
    }

    public static List<CardData> loadCards(Path path, MarketDataCache marketCache) {
        List<CardJson> jsonList = loadCardsFromJson(path.toString(), marketCache);
        return jsonList.stream().map(CardData::new).toList();
    }

    public static List<CardData> loadCards(Path path, MarketDataCache marketCache, BeckettValueCache beckettCache) {
        List<CardJson> jsonList = loadCardsFromJson(path.toString(), marketCache, beckettCache);
        return jsonList.stream().map(CardData::new).toList();
    }

    public static List<CardData> loadCards(
            Path path,
            MarketDataCache marketCache,
            BeckettValueCache beckettCache,
            ValuationOverridesLoader overridesLoader
    ) {
        List<CardJson> jsonList = loadCardsFromJson(path.toString(), marketCache, beckettCache, overridesLoader);
        return jsonList.stream().map(CardData::new).toList();
    }

    public static List<CardJson> loadRawCards(String jsonPath) {
        if (jsonPath == null) return Collections.emptyList();
        return RAW_CARDS_CACHE.computeIfAbsent(jsonPath, CardDataLoader::readRawCardsFromDisk);
    }

    private static List<CardJson> readRawCardsFromDisk(String jsonPath) {
        Path path = Paths.get(jsonPath);

        // 1. Try local file system path first
        if (Files.exists(path)) {
            try (InputStream is = Files.newInputStream(path)) {
                return Collections.unmodifiableList(MAPPER.readValue(is, new TypeReference<List<CardJson>>() {}));
            } catch (IOException e) {
                log.error("Failed to load cards from file path: {}", jsonPath, e);
            }
        }

        // 2. Try classpath resource fallback
        String resourcePath = jsonPath.startsWith("/") ? jsonPath : "/" + jsonPath;
        try (InputStream is = CardDataLoader.class.getResourceAsStream(resourcePath)) {
            if (is != null) {
                return Collections.unmodifiableList(MAPPER.readValue(is, new TypeReference<List<CardJson>>() {}));
            }
        } catch (IOException e) {
            log.error("Failed to load cards from classpath resource: {}", jsonPath, e);
        }

        log.warn("Card dataset not found at {} or on classpath.", jsonPath);
        return Collections.emptyList();
    }
}
