package de.maulmann.pages;


import de.maulmann.core.CardUtils;
import de.maulmann.model.CardData;
import de.maulmann.model.CardIndex;
import de.maulmann.seo.CardMetadataRenderer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Picks the "More from this brand / company" showcase cards for a card detail page.
 *
 * <p>Extracted from {@code CardPageGenerator}; selection order and limits are unchanged because they
 * determine the generated HTML of every card page.
 */
final class RelatedCardFinder {

    private RelatedCardFinder() {}

    static List<Map<String, String>> findSameBrandCards(CardData currentCard, CardIndex index, int limit) {
        if (currentCard == null || index == null || limit <= 0) return Collections.emptyList();
        String brand = currentCard.get("Brand");
        if (!CardUtils.isValidForDisplay(brand)) return Collections.emptyList();

        List<CardData> selected = findCardsByDimension(currentCard, index.getByBrand(brand), null, limit);
        List<Map<String, String>> result = new ArrayList<>();
        for (CardData c : selected) {
            String title = formatShowcaseCardTitle(c);
            String url = getRelativeCardUrl(currentCard, c);
            result.add(Map.of("title", title, "url", url, "stableId", c.stableId != null ? c.stableId : ""));
        }
        return result;
    }

    static List<Map<String, String>> findSameCompanyCards(CardData currentCard, CardIndex index, Set<String> excludeStableIds, int limit) {
        if (currentCard == null || index == null || limit <= 0) return Collections.emptyList();
        String company = currentCard.get("Company");
        if (!CardUtils.isValidForDisplay(company)) return Collections.emptyList();

        List<CardData> selected = findCardsByDimension(currentCard, index.getByCompany(company), excludeStableIds, limit);
        List<Map<String, String>> result = new ArrayList<>();
        for (CardData c : selected) {
            String title = formatShowcaseCardTitle(c);
            String url = getRelativeCardUrl(currentCard, c);
            result.add(Map.of("title", title, "url", url));
        }
        return result;
    }

    private static List<CardData> findCardsByDimension(
            CardData currentCard,
            List<CardData> pool,
            Set<String> excludeStableIds,
            int limit) {
        if (currentCard == null || pool == null || pool.isEmpty() || limit <= 0) return Collections.emptyList();

        String season = currentCard.get("Season");
        List<CardData> selected = new ArrayList<>();
        Set<String> addedIds = new HashSet<>(excludeStableIds != null ? excludeStableIds : Collections.emptySet());
        if (currentCard.stableId != null) addedIds.add(currentCard.stableId);

        // Pass 1: Same season & same dimension
        if (CardUtils.isValidForDisplay(season)) {
            for (CardData c : pool) {
                if (selected.size() >= limit) break;
                if (c.stableId != null && !addedIds.contains(c.stableId) && season.equalsIgnoreCase(c.get("Season"))) {
                    selected.add(c);
                    addedIds.add(c.stableId);
                }
            }
        }

        // Pass 2: Fallback across other seasons if count < limit
        if (selected.size() < limit) {
            for (CardData c : pool) {
                if (selected.size() >= limit) break;
                if (c.stableId != null && !addedIds.contains(c.stableId)) {
                    selected.add(c);
                    addedIds.add(c.stableId);
                }
            }
        }
        return selected;
    }

    private static String formatShowcaseCardTitle(CardData c) {
        String cleanPlayer = CardData.cleanPlayerName(CardMetadataRenderer.getPrimaryPlayer(c));
        String seasonText = CardUtils.isValidForDisplay(c.get("Season")) ? c.get("Season") : "";
        String brandText = CardUtils.isValidForDisplay(c.get("Brand")) ? c.get("Brand") : "";
        String variantText = CardUtils.isValidForDisplay(c.get("Variant")) ? c.get("Variant") : "";
        String printRunText = CardUtils.isValidForDisplay(c.get("Print Run")) ? "(/" + c.get("Print Run") + ")" : "";
        if ("1".equals(c.get("Print Run")) || "1/1".equalsIgnoreCase(c.get("Serial"))) {
            printRunText = "(1/1)";
        }

        StringBuilder sb = new StringBuilder();
        sb.append(cleanPlayer);
        if (!seasonText.isEmpty()) sb.append(" ").append(seasonText);
        if (!brandText.isEmpty()) sb.append(" ").append(brandText);
        if (!variantText.isEmpty() && !variantText.equalsIgnoreCase("Base")) sb.append(" ").append(variantText);
        if (!printRunText.isEmpty()) sb.append(" ").append(printRunText);
        return sb.toString().trim();
    }

    private static String getRelativeCardUrl(CardData currentCard, CardData targetCard) {
        if (currentCard.seasonFolder != null && currentCard.seasonFolder.equalsIgnoreCase(targetCard.seasonFolder)) {
            return targetCard.filename;
        } else {
            return "../" + targetCard.seasonFolder + "/" + targetCard.filename;
        }
    }
}
