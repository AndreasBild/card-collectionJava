package de.maulmann.seo;


import de.maulmann.core.CardUtils;
import de.maulmann.media.CardImageResolver;
import de.maulmann.model.CardData;
import de.maulmann.model.CardIndex;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Service for rendering SEO-optimized titles, headings, meta descriptions,
 * AI snapshot summaries, external links, and related card recommendations.
 */
public class CardMetadataRenderer {

    private static final String RELATIVE_IMAGES_PATH = "../../images";

    public static String getGradingString(CardData c) {
        String gradingCo = c.get("Grading Co.");
        String grade = c.get("Grade");
        if (CardData.isValid(gradingCo) && CardData.isValid(grade)) {
            return gradingCo + "-" + grade;
        } else if (CardData.isValid(gradingCo)) {
            return gradingCo;
        } else if (CardData.isValid(grade)) {
            return grade;
        }
        return "";
    }

    public static String generateBrowserTitle(CardData c, String overviewPage) {
        String player = getPrimaryPlayer(c);
        String number = c.has("Number") ? " #" + c.get("Number") : "";
        String brand = c.get("Brand");
        String season = c.get("Season");
        String variant = c.get("Variant");
        String gradingStr = getGradingString(c);

        StringBuilder sb = new StringBuilder();
        sb.append(player).append(" ").append(season).append(" ").append(brand);
        if (CardData.isValid(variant) && !variant.equalsIgnoreCase("Base")) {
            sb.append(" ").append(variant);
        }
        sb.append(number);
        if (!gradingStr.isEmpty()) {
            sb.append(" ").append(gradingStr);
        }
        sb.append(" | Maulmann Vault");
        return sb.toString();
    }

    public static String generateH1(CardData c) {
        String player = formatMulti(c.get("Player"));
        String season = c.get("Season");
        String brand = c.get("Brand");
        String theme = c.get("Theme");
        String variant = c.get("Variant");
        String number = c.has("Number") ? " #" + c.get("Number") : "";
        String gradingStr = getGradingString(c);

        StringBuilder sb = new StringBuilder();
        sb.append(player).append(" | ").append(season).append(" ").append(brand);
        if (CardData.isValid(theme) && !theme.equalsIgnoreCase(brand)) {
            sb.append(" ").append(theme);
        }
        if (CardData.isValid(variant) && !variant.equalsIgnoreCase("Base")) {
            sb.append(" ").append(variant);
        }
        sb.append(number);
        if (!gradingStr.isEmpty()) {
            sb.append(" ").append(gradingStr);
        }
        return sb.toString();
    }

    public static String generateH1Html(CardData c) {
        String player = formatMulti(c.get("Player"));
        String season = c.get("Season");
        String brand = c.get("Brand");
        String theme = c.get("Theme");
        String variant = c.get("Variant");
        String number = c.has("Number") ? " #" + c.get("Number") : "";
        String gradingStr = getGradingString(c);

        StringBuilder sb = new StringBuilder();
        sb.append("<span class=\"player-name\">").append(player).append("</span><br>");
        sb.append("<span class=\"sub-title\">").append(season).append(" ").append(brand);
        if (CardData.isValid(theme) && !theme.equalsIgnoreCase(brand)) {
            sb.append(" ").append(theme);
        }
        if (CardData.isValid(variant) && !variant.equalsIgnoreCase("Base")) {
            sb.append(" ").append(variant);
        }
        sb.append(number).append("</span>");
        if (!gradingStr.isEmpty()) {
            sb.append("<br><span class=\"sub-title grading-subtitle\">").append(gradingStr).append("</span>");
        }
        return sb.toString();
    }

    public static String generateMetaDescription(CardData c) {
        String player = getPrimaryPlayer(c);
        String season = c.get("Season");
        String brand = c.get("Brand");
        String theme = c.get("Theme");
        String variant = c.get("Variant");

        StringBuilder sb = new StringBuilder();
        sb.append("View details for the ").append(season).append(" ").append(brand).append(" ").append(player);

        if (c.has("Number")) {
            sb.append(" card #").append(c.get("Number"));
        }
        sb.append(" from our ").append(player).append(" Private Collection. ");

        if (CardData.isValid(variant) && !variant.equalsIgnoreCase("Base")) {
            sb.append("Rare ").append(variant).append(" variant. ");
        } else if (CardData.isValid(theme) && !theme.equalsIgnoreCase(brand)) {
            sb.append("Features ").append(theme).append(" design. ");
        }

        String serial = c.get("Serial/Print Run");
        if (CardData.isValid(serial)) {
            sb.append("Numbered ").append(serial).append(". ");
        }

        sb.append("A must-see for any ").append(player).append(" Super Collector. High-res scans and hobby history.");

        String result = sb.toString();
        if (result.length() > 160) {
            result = result.substring(0, 157) + "...";
        }
        return result;
    }

    /**
     * Formats the serial / print run label for titles, alt text, and JSON-LD (e.g. {@code "47/90"}, {@code "1/1"},
     * {@code "/99"}, or {@code "#47"}). Returns an empty string if the card is unnumbered.
     */
    public static String formatSerialLabel(CardData c) {
        if (c == null) return "";
        String combined = c.get("Serial/Print Run");
        if (CardData.isValid(combined)) {
            return combined.trim();
        }
        String serial = c.get("Serial");
        String printRun = c.get("Print Run");
        boolean hasSerial = CardData.isValid(serial);
        boolean hasPrintRun = CardData.isValid(printRun);
        if (hasSerial && hasPrintRun) {
            return serial.trim() + "/" + printRun.trim();
        }
        if (hasPrintRun) {
            String pr = printRun.trim();
            return "1".equals(pr) ? "1/1" : "/" + pr;
        }
        if (hasSerial) {
            String s = serial.trim();
            return s.contains("/") ? s : "#" + s;
        }
        return "";
    }

    /**
     * Builds a clean, non-redundant canonical card label following the SEO schema:
     * {@code [Player] [Season] [Company] [Brand] [Theme] [Variant] [#Number] [Serial]}.
     */
    public static String buildCanonicalCardLabel(CardData c) {
        if (c == null) return "";
        List<String> parts = new ArrayList<>();

        String player = formatMulti(c.get("Player"));
        if (CardData.isValid(player)) parts.add(player.trim());

        String season = c.get("Season");
        if (CardData.isValid(season)) parts.add(season.trim());

        String company = c.get("Company");
        String brand = c.get("Brand");
        boolean hasBrand = CardData.isValid(brand);
        if (CardData.isValid(company)) {
            String cleanCo = company.trim();
            if (!hasBrand || !brand.trim().toLowerCase().startsWith(cleanCo.toLowerCase())) {
                parts.add(cleanCo);
            }
        }
        if (hasBrand) parts.add(brand.trim());

        String theme = c.get("Theme");
        String variant = c.get("Variant");
        boolean hasNonBaseVariant = CardData.isValid(variant) && !variant.equalsIgnoreCase("Base");
        if (CardData.isValid(theme)) {
            String cleanTheme = theme.trim();
            boolean redundantWithBrand = hasBrand && cleanTheme.equalsIgnoreCase(brand.trim());
            boolean genericBaseSet = cleanTheme.equalsIgnoreCase("Base Set") && hasNonBaseVariant;
            if (!redundantWithBrand && !genericBaseSet) {
                parts.add(cleanTheme);
            }
        }
        if (hasNonBaseVariant) {
            parts.add(variant.trim());
        }

        if (c.has("Number")) {
            String num = c.get("Number").trim();
            if (!num.isEmpty()) {
                parts.add(num.startsWith("#") ? num : "#" + num);
            }
        }

        String serial = formatSerialLabel(c);
        if (!serial.isEmpty()) {
            parts.add(serial);
        }

        return String.join(" ", parts).replaceAll("\\s{2,}", " ").trim();
    }

    private static String buildCardDescriptorWithoutPlayer(CardData c) {
        List<String> parts = new ArrayList<>();
        String season = c.get("Season");
        if (CardData.isValid(season)) parts.add(season.trim());

        String company = c.get("Company");
        String brand = c.get("Brand");
        boolean hasBrand = CardData.isValid(brand);
        if (CardData.isValid(company)) {
            String cleanCo = company.trim();
            if (!hasBrand || !brand.trim().toLowerCase().startsWith(cleanCo.toLowerCase())) {
                parts.add(cleanCo);
            }
        }
        if (hasBrand) parts.add(brand.trim());

        String theme = c.get("Theme");
        String variant = c.get("Variant");
        boolean hasNonBaseVariant = CardData.isValid(variant) && !variant.equalsIgnoreCase("Base");
        if (CardData.isValid(theme)) {
            String cleanTheme = theme.trim();
            boolean redundantWithBrand = hasBrand && cleanTheme.equalsIgnoreCase(brand.trim());
            boolean genericBaseSet = cleanTheme.equalsIgnoreCase("Base Set") && hasNonBaseVariant;
            if (!redundantWithBrand && !genericBaseSet) {
                parts.add(cleanTheme);
            }
        }
        if (hasNonBaseVariant) parts.add(variant.trim());
        if (c.has("Number")) {
            String num = c.get("Number").trim();
            if (!num.isEmpty()) parts.add(num.startsWith("#") ? num : "#" + num);
        }
        return String.join(" ", parts).replaceAll("\\s{2,}", " ").trim();
    }

    public static String generateAltText(CardData c, String view) {
        String side = "back".equalsIgnoreCase(view) ? "Back" : "Front";
        return buildCanonicalCardLabel(c) + " - " + side;
    }

    public static String generateImgTitle(CardData c, String view) {
        return generateAltText(c, view);
    }

    /**
     * Generates a distinct, natural semantic caption for visible {@code <figcaption>} elements and XML
     * {@code <image:caption>} tags so Google Images receives richer context than a duplicate of {@code alt}.
     */
    public static String generateCaption(CardData c, String view) {
        if (c == null) return "";
        String player = formatMulti(c.get("Player"));
        if (!CardData.isValid(player)) player = getPrimaryPlayer(c);
        String descriptor = buildCardDescriptorWithoutPlayer(c);
        String team = formatMulti(c.get("Team"));
        String serial = formatSerialLabel(c);
        String gradingStr = getGradingString(c);

        if ("back".equalsIgnoreCase(view)) {
            StringBuilder sb = new StringBuilder();
            sb.append("Back scan of ").append(player).append("'s ").append(descriptor);
            if (CardData.isValid(team)) {
                sb.append(" (").append(team).append(")");
            }
            sb.append(" displaying career statistics, set details, and manufacturer licensing.");
            return sb.toString().replaceAll("\\s{2,}", " ").trim();
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Front scan of ").append(player).append("'s ").append(descriptor);
        if (CardData.isValid(team)) {
            sb.append(" (").append(team).append(")");
        }

        List<String> highlights = new ArrayList<>();
        if (c.isRookie()) highlights.add("Rookie Card");
        if (c.isAutograph()) highlights.add("certified autograph");
        if (c.isPatch()) highlights.add("game-used memorabilia");
        if (c.isOneOfOne()) {
            highlights.add("unique 1/1 edition");
        } else if (!serial.isEmpty()) {
            highlights.add("numbered " + serial);
        }
        if (!gradingStr.isEmpty()) {
            highlights.add("graded " + gradingStr);
        }
        if (!highlights.isEmpty()) {
            sb.append(", featuring ").append(String.join(", ", highlights));
        }
        sb.append(".");
        return sb.toString().replaceAll("\\s{2,}", " ").trim();
    }

    public static String generateAiSnapshotText(CardData c) {
        String player = formatMulti(c.get("Player"));
        String season = c.get("Season");
        String company = c.get("Company");
        String brand = c.get("Brand");
        String theme = c.get("Theme");
        String variant = c.get("Variant");
        String number = c.get("Number");
        String team = formatMulti(c.get("Team"));
        String serialLabel = formatSerialLabel(c);
        String gradingStr = getGradingString(c);

        StringBuilder sb = new StringBuilder();
        // Sentence 1: Identity (Year, Manufacturer, Brand/Set, Player, Team, Card #, Rookie status)
        sb.append("This ").append(season);
        boolean hasBrand = CardData.isValid(brand);
        if (CardData.isValid(company)) {
            String cleanCo = company.trim();
            if (!hasBrand || !brand.trim().toLowerCase().startsWith(cleanCo.toLowerCase())) {
                sb.append(" ").append(cleanCo);
            }
        }
        if (hasBrand) {
            sb.append(" ").append(brand.trim());
        }
        if (CardData.isValid(theme) && !theme.equalsIgnoreCase(brand)) {
            sb.append(" (").append(theme).append(")");
        }
        if (c.isRookie()) {
            sb.append(" official Rookie Card (RC)");
        } else {
            sb.append(" basketball card");
        }
        sb.append(" features ").append(player);
        if (CardData.isValid(team)) {
            sb.append(" with the ").append(team);
        }
        if (CardData.isValid(number) && !number.equals("-")) {
            sb.append(", card #").append(number.startsWith("#") ? number.substring(1) : number);
        }
        sb.append(".");

        // Sentence 2: Rarity, parallel, serial/print run, auto, patch, pack odds
        boolean hasVariant = CardData.isValid(variant) && !variant.equalsIgnoreCase("Base");
        if (hasVariant || !serialLabel.isEmpty() || c.isOneOfOne()) {
            sb.append(" ");
            if (hasVariant) {
                sb.append("This is the ").append(variant).append(" parallel variation");
                if (c.isOneOfOne()) {
                    sb.append(", a unique 1-of-1 Masterpiece (print run of 1).");
                } else if (!serialLabel.isEmpty()) {
                    sb.append(" with a print run of ").append(serialLabel).append(".");
                } else {
                    sb.append(".");
                }
            } else if (c.isOneOfOne()) {
                sb.append("This is a unique 1-of-1 Masterpiece (print run of 1).");
            } else {
                sb.append("This limited edition card carries a print run of ").append(serialLabel).append(".");
            }
        }

        List<String> specialFeatures = new ArrayList<>();
        if (c.isAutograph()) specialFeatures.add("an official manufacturer-certified autograph");
        if (c.isPatch()) specialFeatures.add("an authentic game-used memorabilia swatch");
        if (!specialFeatures.isEmpty()) {
            sb.append(" It includes ").append(String.join(" and ", specialFeatures)).append(".");
        }

        if (c.has("Pack Odds")) {
            sb.append(" Factory pack insertion odds: ").append(c.get("Pack Odds")).append(".");
        }

        // Sentence 3: Grading & Population census or archival vault provenance
        if (!gradingStr.isEmpty()) {
            sb.append(" Professionally graded ").append(gradingStr);
            if (c.popTotal != null && c.popTotal > 0) {
                sb.append(" with a total population of ").append(c.popTotal);
                if (c.popHigher != null) {
                    sb.append(c.popHigher == 0 ? " (highest graded, none higher)" : " (" + c.popHigher + " graded higher)");
                }
            }
            sb.append(".");
        } else {
            sb.append(" Preserved in the private ").append(getPrimaryPlayer(c)).append(" Super Collector archive with front and back collector reference documentation.");
        }

        return sb.toString().replaceAll("\\s{2,}", " ").trim();
    }

    public static List<Map<String, String>> findRelatedCards(CardData target, CardIndex index, int limit, Set<String> rareCardIds) {
        if (target == null || index == null || limit <= 0) return Collections.emptyList();

        List<CardData> candidates = index.getCandidatesForRelated(target);
        Map<CardData, Integer> scored = new HashMap<>();

        for (CardData c : candidates) {
            if (c.stableId != null && c.stableId.equals(target.stableId)) continue;

            int score = 0;
            if (c.get("Season").equals(target.get("Season"))) score += 10;

            String cBrand = c.get("Brand");
            String tBrand = target.get("Brand");
            if (cBrand.equalsIgnoreCase(tBrand)) score += 8;
            else if (cBrand.contains(tBrand) || tBrand.contains(cBrand)) score += 5;

            if (c.get("Company").equals(target.get("Company"))) score += 3;

            String cPlayer = c.get("Player");
            String tPlayer = target.get("Player");
            if (cPlayer.equals(tPlayer)) score += 15;

            boolean targetIsRare = rareCardIds != null && rareCardIds.contains(target.stableId);
            boolean cIsRare = rareCardIds != null && rareCardIds.contains(c.stableId);
            if (targetIsRare && cIsRare) score += 7;

            scored.put(c, score);
        }

        List<CardData> top = scored.entrySet().stream()
                .sorted((e1, e2) -> {
                    int cmp = Integer.compare(e2.getValue(), e1.getValue());
                    if (cmp != 0) return cmp;
                    if (e1.getKey().stableId != null && e2.getKey().stableId != null) {
                        return e1.getKey().stableId.compareTo(e2.getKey().stableId);
                    }
                    return e1.getKey().filename.compareTo(e2.getKey().filename);
                })
                .limit(limit)
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());

        List<Map<String, String>> result = new ArrayList<>();
        for (CardData c : top) {
            Map<String, String> item = new HashMap<>();
            String relUrl = "../" + c.seasonFolder + "/" + c.filename;
            item.put("title", generateH1(c));
            item.put("url", relUrl);
            item.put("link", relUrl);

            String rawImageBase = c.getRawImageBase();
            String imageBaseName = CardImageResolver.resolveDiskImageBase(c.seasonFolder, rawImageBase, c);
            String imgBase = RELATIVE_IMAGES_PATH + "/" + c.seasonFolder + "/" + imageBaseName + "-front";
            String thumbAvif = imgBase + "-200w.avif";
            String thumbFallback = imgBase + ".avif";

            item.put("imgBase", imgBase);
            item.put("thumbWebp", thumbAvif);
            item.put("thumbAvif", thumbAvif);
            item.put("thumb", thumbAvif);
            item.put("thumbFallback", thumbFallback);
            String frontAlt = generateAltText(c, "front");
            boolean hasFrontScan = CardImageResolver.hasScanOrUnindexed(c.seasonFolder, imageBaseName, "front");
            item.put("alt", frontAlt);
            item.put("imgTitle", generateImgTitle(c, "front"));
            item.put("hasFrontScan", String.valueOf(hasFrontScan));
            item.put("variant", c.has("Variant") ? c.get("Variant") : "Base");
            item.put("season", c.get("Season"));
            item.put("brand", c.get("Brand"));
            item.put("meta", c.get("Season") + " " + c.get("Brand") + (c.has("Variant") ? " - " + c.get("Variant") : ""));

            result.add(item);
        }
        return result;
    }

    public static boolean isRareParallel(CardData c) {
        String variant = c.get("Variant").toLowerCase();
        String theme = c.get("Theme").toLowerCase();
        return variant.contains("refractor") || variant.contains("pmg") || variant.contains("ruby") ||
                variant.contains("autograph") || variant.contains("patch") || c.has("Serial") ||
                theme.contains("flawless") || theme.contains("exquisite");
    }

    public static List<Map<String, String>> generateExternalLinks(CardData c) {
        List<Map<String, String>> links = new ArrayList<>();

        String primaryPlayer = getPrimaryPlayer(c);
        String cleanPlayer = CardData.cleanPlayerName(primaryPlayer);
        String season = c.get("Season");
        String brand = c.get("Brand");
        String variant = c.get("Variant");
        String number = c.get("Number");

        String ebayQuery = cleanPlayer + " " + season + " " + brand + " " + (CardData.isValid(variant) && !variant.equals("Base") ? variant : "") + " " + (CardData.isValid(number) ? "#" + number : "");
        String ebayUrl = "https://www.ebay.com/sch/i.html?_nkw=" + ebayQuery.trim().replace(" ", "+");
        links.add(Map.of("name", "Similar cards on eBay", "url", ebayUrl, "icon", "ebay"));

        String bkpQuery = cleanPlayer + " " + season + " " + brand;
        String bkpUrl = "https://www.beckett.com/search?q=" + bkpQuery.trim().replace(" ", "+");
        links.add(Map.of("name", "Beckett Checklist", "url", bkpUrl, "icon", "beckett"));

        if (cleanPlayer.equalsIgnoreCase("Juwan Howard")) {
            links.add(Map.of("name", "Juwan Howard Career Stats", "url", "https://www.basketball-reference.com/players/h/howarju01.html", "icon", "bref"));
        } else {
            String wikiUrl = "https://en.wikipedia.org/wiki/" + cleanPlayer.replace(" ", "_");
            links.add(Map.of("name", " Wikipedia Profile", "url", wikiUrl, "icon", "wiki"));
        }

        return links;
    }

    public static String getSeasonHighlights(CardData c, String overviewPage, TriviaManager triviaManager) {
        if (triviaManager != null) {
            String triviaText = triviaManager.getTrivia("playerHighlights", c.attributes);
            if (triviaText != null && !triviaText.trim().isEmpty()) {
                return triviaText;
            }
        }

        String p = getPrimaryPlayerName(c.get("Player"));
        if ("Baseball.html".equals(overviewPage) || isBaseballPlayer(p)) {
            return p + " is an iconic Major League Baseball player featured in this premium sports memorabilia release.";
        }

        StringBuilder sb = new StringBuilder();
        sb.append(p);
        String team = c.get("Team");
        if (team != null && !team.isBlank()) {
            sb.append(" starred for the ").append(team);
        } else {
            sb.append(" is highlighted");
        }
        String season = c.get("Season");
        if (season != null && !season.isBlank()) {
            sb.append(" during the ").append(season).append(" campaign");
        }
        sb.append(", capturing his court presence and veteran leadership.");
        if (c.isRookie()) {
            sb.append(" This issue represents a key rookie-year appearance from his introductory season in professional basketball.");
        } else if (c.isAutograph()) {
            sb.append(" This piece is further distinguished by an official manufacturer-certified autograph.");
        } else if (c.isPatch()) {
            sb.append(" The card embeds authentic game-worn memorabilia celebrating his professional tenure.");
        }
        return sb.toString();
    }

    public static String getEraContext(CardData c, String overviewPage, TriviaManager triviaManager) {
        String p = getPrimaryPlayerName(c.get("Player"));
        if ("Baseball.html".equals(overviewPage) || isBaseballPlayer(p)) {
            return "MLB Baseball Autograph & Relic Era: Premium certified signatures and authentic game-used memorabilia preserved for baseball collectors.";
        }
        if ("Flawless.html".equals(overviewPage) || "Panini.html".equals(overviewPage)) {
            return "Ultra-High-End Premium Era: Featuring low-numbered parallel cards, certified signatures, and game-worn patch swatches of basketball icons.";
        }

        if (triviaManager != null) {
            String triviaText = triviaManager.getTrivia("eraContext", c.attributes);
            if (triviaText != null && !triviaText.trim().isEmpty()) {
                return triviaText;
            }
        }

        String brand = c.get("Brand");
        String company = c.get("Company");
        String season = c.get("Season");
        StringBuilder sb = new StringBuilder();
        if (season != null && !season.isBlank()) {
            sb.append(season).append(" Hobby Era: ");
        } else {
            sb.append("Contemporary Basketball Hobby Era: ");
        }
        if (brand != null && !brand.isBlank()) {
            sb.append("The ").append(brand).append(" release");
            if (company != null && !company.isBlank() && !brand.toLowerCase().contains(company.toLowerCase())) {
                sb.append(" by ").append(company);
            }
            sb.append(" exemplifies ");
        } else {
            sb.append("This era represents ");
        }
        if (c.has("Print Run") || c.has("Serial")) {
            sb.append("the advent of limited serial-numbered chase cards and premium finishing techniques that shaped modern sports card collecting.");
        } else if (c.isRefractorOrFoil()) {
            sb.append("the widespread adoption of premium refractive foil and chromium card chemistry that redefined 90s aesthetic standards.");
        } else {
            sb.append("groundbreaking photography and innovative insert architectures that defined the golden age of basketball card collecting.");
        }
        return sb.toString();
    }

    public static String getPrimaryPlayer(CardData c) {
        return (c != null) ? c.getPrimaryPlayer() : "Juwan Howard";
    }

    public static String getPrimaryPlayerName(String player) {
        if (player == null) return "";
        return player.contains(",") ? player.split(",")[0].trim() : player.trim();
    }

    public static boolean isBaseballPlayer(String p) {
        if (p == null) return false;
        String l = p.toLowerCase();
        return l.contains("gagne") || l.contains("bunning") || l.contains("ozzie") ||
                l.contains("carlton") || l.contains("will clark") || l.contains("griffey");
    }

    public static String formatMulti(String s) {
        return CardUtils.formatMulti(s);
    }
}
