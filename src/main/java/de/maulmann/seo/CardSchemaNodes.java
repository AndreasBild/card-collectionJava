package de.maulmann.seo;


import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import de.maulmann.core.CardUtils;
import de.maulmann.model.CardData;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the Schema.org {@code VisualArtwork} and {@code Product} nodes for a card page.
 *
 * <p>Extracted from {@code CardSchemaGenerator}; node content is moved verbatim because crawlers read it.
 */
final class CardSchemaNodes {

    private static final String BASE_URL = CardUtils.BASE_URL;

    private CardSchemaNodes() {}

    static ObjectNode buildArtwork(CardData c, String desc, String h1Title, String cardUrl, String frontImgUrl, String backImgUrl) {
        String playerPrimary = c.get("Player");
        if (playerPrimary != null && playerPrimary.contains(",")) playerPrimary = playerPrimary.split(",")[0].trim();
        String companyName = c.get("Company");

        ObjectNode artwork = JsonLd.object();
        artwork.put("@type", "VisualArtwork");
        artwork.put("@id", cardUrl + "#artwork");
        artwork.put("mainEntityOfPage", cardUrl);
        artwork.put("name", JsonLd.s(h1Title));
        artwork.putArray("image").add(frontImgUrl).add(backImgUrl);
        artwork.put("description", JsonLd.s(desc));
        if (isValid(companyName)) {
            ObjectNode creator = artwork.putObject("creator");
            creator.put("@type", "Organization");
            creator.put("name", companyName);
        }

        String year = extractYear(c.get("Season"));
        if (year != null) {
            artwork.put("dateCreated", year);
        }

        String editionInfo = c.get("Serial/Print Run");
        if (!isValid(editionInfo)) {
            if (c.has("Serial") && c.has("Print Run")) {
                editionInfo = c.get("Serial") + " / " + c.get("Print Run");
            } else if (c.has("Print Run")) {
                editionInfo = "Print Run: " + c.get("Print Run");
            } else if (c.has("Serial")) {
                editionInfo = "Serial #" + c.get("Serial");
            }
        }
        if (isValid(editionInfo)) {
            artwork.put("artEdition", editionInfo);
        }

        ObjectNode about = artwork.putObject("about");
        about.put("@type", "Person");
        about.put("name", JsonLd.s(formatMulti(c.get("Player"))));
        if (isValid(playerPrimary) && playerPrimary.equalsIgnoreCase("Juwan Howard")) {
            about.putArray("sameAs")
                    .add("https://www.wikidata.org/wiki/Q358748")
                    .add("https://en.wikipedia.org/wiki/Juwan_Howard")
                    .add("https://www.basketball-reference.com/players/h/howarju01.html")
                    .add("https://www.nba.com/stats/player/434");
            about.put("jobTitle", "Professional Basketball Player & Coach");
            ObjectNode memberOf = about.putObject("memberOf");
            memberOf.put("@type", "SportsOrganization");
            memberOf.put("name", "National Basketball Association");
        } else if (isValid(playerPrimary)) {
            String cleanPrimary = CardData.cleanPlayerName(playerPrimary);
            about.put("sameAs", "https://en.wikipedia.org/wiki/" + cleanPrimary.replace(" ", "_"));
        }
        artwork.put("artMedium", "Trading Card");
        String surface = detectArtworkSurface(c);
        if (surface != null) {
            artwork.put("artworkSurface", surface);
        }
        artwork.put("artform", "Sports Memorabilia");
        return artwork;
    }

    static ObjectNode buildProduct(CardData c, String desc, String h1Title, String cardUrl, String frontImgUrl, String backImgUrl) {
        ObjectNode product = JsonLd.object();
        product.put("@context", "https://schema.org");
        product.put("@type", "Product");
        product.put("@id", cardUrl + "#product");
        product.put("mainEntityOfPage", cardUrl);
        product.put("name", JsonLd.s(h1Title));
        product.putArray("image").add(frontImgUrl).add(backImgUrl);
        product.put("description", JsonLd.s(desc));
        product.put("sku", String.valueOf(c.stableId));

        if (isValid(c.get("Number"))) {
            product.put("mpn", c.get("Number"));
        }
        if (isValid(c.get("Brand"))) {
            ObjectNode brand = product.putObject("brand");
            brand.put("@type", "Brand");
            brand.put("name", c.get("Brand"));
        }
        if (isValid(c.get("Company"))) {
            ObjectNode manufacturer = product.putObject("manufacturer");
            manufacturer.put("@type", "Organization");
            manufacturer.put("name", c.get("Company"));
        }

        boolean isGemMint = false;
        if (c.has("Grade")) {
            String grade = c.get("Grade");
            isGemMint = grade.contains("10") || grade.contains("9.5") || grade.equalsIgnoreCase("Gem Mint") || grade.equalsIgnoreCase("Pristine");
        }
        String conditionUri = isGemMint ? "https://schema.org/NewCondition" : "https://schema.org/UsedCondition";

        if (c.has("Grade") || c.has("Grading Co.")) {
            product.put("itemCondition", conditionUri);
        }

        String color = detectColor(c.get("Variant"));
        if (color != null) {
            product.put("color", color);
        }

        product.put("category", "Sports Trading Cards");
        if (isHolyGrail(c)) {
            product.put("material", "Premium Hobby Parallel");
        }

        Double offerVal = null;
        if (c.estimatedValue != null && c.estimatedValue > 0.0) {
            offerVal = c.estimatedValue;
        } else if (c.lastSoldPrice != null && c.lastSoldPrice > 0.0) {
            offerVal = c.lastSoldPrice;
        }
        if (offerVal != null) {
            String offerPrice = String.format(Locale.US, "%.2f", offerVal);
            ObjectNode offer = product.putObject("offers");
            offer.put("@type", "Offer");
            offer.put("price", offerPrice);
            offer.put("priceCurrency", "USD");
            offer.put("availability", "https://schema.org/InStock");
            offer.put("itemCondition", conditionUri);
            ObjectNode seller = offer.putObject("seller");
            seller.put("@type", "Person");
            seller.put("name", "Andreas Bild");
        }

        ArrayNode props = JsonLd.array();
        if (isValid(c.get("Serial/Print Run"))) {
            addProperty(props, "Serial / Print Run", c.get("Serial/Print Run"));
        } else if (c.has("Serial")) {
            addProperty(props, "Serial Number", c.get("Serial"));
        }
        if (c.has("Pack Odds")) addProperty(props, "Pack Insertion Odds", c.get("Pack Odds"));
        if (c.has("Grade")) addProperty(props, "Grade", c.get("Grade"));
        if (c.has("Grading Co.")) addProperty(props, "Grading Company", c.get("Grading Co."));
        if (c.certNumber != null && !c.certNumber.isBlank()) addProperty(props, "Certification Number", c.certNumber);
        if (c.has("Rookie") && c.get("Rookie").equalsIgnoreCase("Yes")) addProperty(props, "Rookie Card", "Yes");
        if (c.has("Autograph") && c.get("Autograph").equalsIgnoreCase("Yes")) addProperty(props, "Autograph", "Certified Authentic");
        if (c.has("Memorabilia") && c.get("Memorabilia").equalsIgnoreCase("Yes")) addProperty(props, "Memorabilia", "Game-Used / Patch");
        if (c.popTotal != null && c.popTotal > 0) addProperty(props, "PSA Population", String.valueOf(c.popTotal));
        if (c.popHigher != null) addProperty(props, "PSA Higher Grades", String.valueOf(c.popHigher));
        if (c.lastSoldDate != null && !c.lastSoldDate.isBlank()) addProperty(props, "Last Sale Date", c.lastSoldDate);
        if (!props.isEmpty()) {
            product.set("additionalProperty", props);
        }
        return product;
    }

    private static void addProperty(ArrayNode props, String name, String value) {
        ObjectNode p = props.addObject();
        p.put("@type", "PropertyValue");
        p.put("name", name);
        p.put("value", JsonLd.s(value));
    }

    private static final Pattern YEAR_PATTERN = Pattern.compile("\\b(19\\d{2}|20\\d{2})\\b");

    private static String extractYear(String season) {
        if (season == null) return null;
        Matcher matcher = YEAR_PATTERN.matcher(season);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    private static String detectColor(String variant) {
        if (!isValid(variant)) return null;
        String lower = variant.toLowerCase();
        if (lower.contains("ruby")) return "Ruby";
        if (lower.contains("gold")) return "Gold";
        if (lower.contains("emerald")) return "Emerald";
        if (lower.contains("red")) return "Red";
        if (lower.contains("blue")) return "Blue";
        if (lower.contains("green")) return "Green";
        if (lower.contains("purple")) return "Purple";
        if (lower.contains("orange")) return "Orange";
        if (lower.contains("black")) return "Black";
        if (lower.contains("silver")) return "Silver";
        if (lower.contains("bronze")) return "Bronze";
        if (lower.contains("platinum")) return "Platinum";
        if (lower.contains("pink")) return "Pink";
        if (lower.contains("yellow")) return "Yellow";
        if (lower.contains("teal")) return "Teal";
        return null;
    }

    private static String detectArtworkSurface(CardData c) {
        String variant = c.get("Variant").toLowerCase();
        String company = c.get("Company").toLowerCase();
        String brand = c.get("Brand").toLowerCase();
        String theme = c.get("Theme").toLowerCase();

        if (variant.contains("refractor") || theme.contains("refractor") || brand.contains("chrome") || company.contains("topps chrome")) {
            return "Chromium / Refractor Foil";
        }
        if (variant.contains("pmg") || variant.contains("precious metal") || theme.contains("precious metal")) {
            return "Precious Metal Foil";
        }
        if (variant.contains("holo") || theme.contains("holo") || variant.contains("hologram") || theme.contains("hologram")) {
            return "Holographic Foil";
        }
        if (variant.contains("gold") || variant.contains("platinum") || variant.contains("silver") || variant.contains("ruby") || variant.contains("emerald") || variant.contains("diamond") || variant.contains("flawless")) {
            return "Foil Stamp / Metallic Alloy Finish";
        }
        if (brand.contains("finest") || brand.contains("spectra") || brand.contains("prizm") || brand.contains("select") || brand.contains("optic")) {
            return "Chromium Stock";
        }
        return "Premium Trading Card Stock";
    }

    static boolean isHolyGrail(CardData c) {
        String theme = c.get("Theme").toLowerCase();
        String variant = c.get("Variant").toLowerCase();
        return theme.contains("precious metal gems") || theme.contains("ruby") || theme.contains("flawless") ||
                variant.contains("precious metal gems") || variant.contains("pmg") || variant.contains("ruby") ||
                variant.contains("masterpiece") || variant.contains("1/1") || variant.contains("flawless");
    }

    static boolean isValid(String str) {
        return CardUtils.isValidForSchema(str);
    }

    private static String formatMulti(String val) {
        return CardUtils.formatMulti(val);
    }
}
