package de.maulmann.pages;


import static org.junit.jupiter.api.Assertions.*;

import de.maulmann.model.CardData;
import de.maulmann.model.CardIndex;
import de.maulmann.model.CardJson;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("RelatedCardFinder")
class RelatedCardFinderTest {

    private static CardData card(String id, String season, String brand, String company, String variant) {
        CardJson json = CardJson.builder()
                .player("Juwan Howard")
                .season(season)
                .brand(brand)
                .company(company)
                .variant(variant)
                .cardNumber(id)
                .build();
        return new CardData(json, id);
    }

    private static CardIndex index(CardData... cards) {
        return new CardIndex(List.of(cards));
    }

    @Test
    @DisplayName("same-brand search excludes the current card and prefers the same season first")
    void sameBrandPrefersSameSeason() {
        CardData current = card("a1", "1997-98", "Metal Universe", "Fleer", "Base");
        CardData otherSeason = card("b2", "1998-99", "Metal Universe", "Fleer", "Base");
        CardData sameSeason = card("c3", "1997-98", "Metal Universe", "Fleer", "Gold");

        List<Map<String, String>> result =
                RelatedCardFinder.findSameBrandCards(current, index(current, otherSeason, sameSeason), 6);

        assertEquals(2, result.size());
        assertEquals("c3", result.get(0).get("stableId"), "same-season card must come first");
        assertEquals("b2", result.get(1).get("stableId"), "other season is only a fallback");
        assertTrue(result.stream().noneMatch(m -> "a1".equals(m.get("stableId"))), "never the card itself");
    }

    @Test
    @DisplayName("limit is honoured")
    void limitIsHonoured() {
        CardData current = card("a1", "1997-98", "Metal Universe", "Fleer", "Base");
        CardData x = card("b2", "1997-98", "Metal Universe", "Fleer", "Gold");
        CardData y = card("c3", "1997-98", "Metal Universe", "Fleer", "Silver");

        assertEquals(1, RelatedCardFinder.findSameBrandCards(current, index(current, x, y), 1).size());
    }

    @Test
    @DisplayName("same-company search skips ids supplied in the exclusion set")
    void sameCompanyHonoursExclusions() {
        CardData current = card("a1", "1997-98", "Metal Universe", "Fleer", "Base");
        CardData excluded = card("b2", "1997-98", "Flair", "Fleer", "Base");
        CardData kept = card("c3", "1997-98", "Ultra", "Fleer", "Base");

        List<Map<String, String>> result = RelatedCardFinder.findSameCompanyCards(
                current, index(current, excluded, kept), Set.of("b2"), 6);

        assertEquals(1, result.size());
        assertTrue(result.get(0).get("title").contains("Ultra"));
    }

    @Test
    @DisplayName("invalid input yields an empty list instead of throwing")
    void invalidInputIsEmpty() {
        CardData current = card("a1", "1997-98", "Metal Universe", "Fleer", "Base");
        assertTrue(RelatedCardFinder.findSameBrandCards(null, index(current), 6).isEmpty());
        assertTrue(RelatedCardFinder.findSameBrandCards(current, null, 6).isEmpty());
        assertTrue(RelatedCardFinder.findSameBrandCards(current, index(current), 0).isEmpty());
        assertTrue(RelatedCardFinder.findSameCompanyCards(current, index(current), null, -1).isEmpty());
    }

    @Test
    @DisplayName("cards without a usable brand have no same-brand results")
    void blankBrandIsEmpty() {
        CardData current = card("a1", "1997-98", "", "Fleer", "Base");
        assertTrue(RelatedCardFinder.findSameBrandCards(current, index(current), 6).isEmpty());
    }

    @Test
    @DisplayName("links stay relative within a season and step up a folder across seasons")
    void relativeLinks() {
        CardData current = card("a1", "1997-98", "Metal Universe", "Fleer", "Base");
        CardData same = card("b2", "1997-98", "Metal Universe", "Fleer", "Gold");
        CardData other = card("c3", "1998-99", "Metal Universe", "Fleer", "Silver");

        List<Map<String, String>> result =
                RelatedCardFinder.findSameBrandCards(current, index(current, same, other), 6);

        assertEquals(same.filename, result.get(0).get("url"));
        assertEquals("../1998-99/" + other.filename, result.get(1).get("url"));
    }

    @Test
    @DisplayName("CardPageGenerator keeps its public delegates")
    void generatorDelegatesStillWork() {
        CardData current = card("a1", "1997-98", "Metal Universe", "Fleer", "Base");
        CardData other = card("b2", "1997-98", "Metal Universe", "Fleer", "Gold");
        assertEquals(
                RelatedCardFinder.findSameBrandCards(current, index(current, other), 6),
                CardPageGenerator.findSameBrandCards(current, index(current, other), 6));
    }
}
