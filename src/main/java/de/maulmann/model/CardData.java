package de.maulmann.model;


import de.maulmann.core.CardUtils;
import de.maulmann.core.HashUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Rich domain model for a single Trading Card page and entity representation.
 */
public class CardData {

    private static final Pattern PATTERN_LEADING_ZEROS = Pattern.compile("^0+");
    private static final Pattern PATTERN_CLEAN_FILENAME_CHARS = Pattern.compile("[^a-zA-Z0-9\\-_]");
    private static final Pattern PATTERN_CLEAN_PLAYER_QUOTES = Pattern.compile("[\"“„”«»'].*?[\"“„”«»']");
    private static final ConcurrentHashMap<String, CardData> CARD_DATA_CACHE = new ConcurrentHashMap<>();

    /**
     * Returns a cached CardData for the given CardJson, avoiding redundant attribute mapping and MD5 hashing.
     */
    public static CardData computeCardData(CardJson c) {
        String fingerprint = (c.id() != null ? c.id() : "") + "|" +
                (c.player() != null ? c.player() : "") + "|" +
                (c.season() != null ? c.season() : "") + "|" +
                (c.brand() != null ? c.brand() : "") + "|" +
                (c.variant() != null ? c.variant() : "") + "|" +
                (c.cardNumber() != null ? c.cardNumber() : "") + "|" +
                (c.serialNumber() != null ? c.serialNumber() : "") + "|" +
                (c.gradingCompany() != null ? c.gradingCompany() : "") + "|" +
                (c.grade() != null ? c.grade() : "") + "|" +
                (c.certNumber() != null ? c.certNumber() : "");
        return CARD_DATA_CACHE.computeIfAbsent(fingerprint, k -> new CardData(c, null));
    }

    public final Map<String, String> attributes;
    public final CardJson sourceJson;
    public final List<PricePoint> priceHistory;
    public final Double estimatedValue;
    public final Double lastSoldPrice;
    public final String lastSoldDate;
    public final Double purchasePrice;
    public final Double beckettValue;
    public final Integer popTotal;
    public final Integer popHigher;
    public final String id;
    public final String certNumber;
    public String stableId;
    public String filenameBase;
    public String filename;
    public String seasonFolder;
    public String fullRelativePath;

    public CardData(CardJson c) {
        this(c, null);
    }

    public CardData(CardJson c, String uniqueId) {
        this.sourceJson = c;
        this.id = c.id();
        this.attributes = new HashMap<>();
        if (c.player() != null) {
            this.attributes.put("Player", c.player());
        } else if (c.collection() != null && !c.collection().trim().isEmpty()) {
            this.attributes.put("Player", c.collection());
        }
        if (c.season() != null) this.attributes.put("Season", c.season());
        if (c.team() != null) this.attributes.put("Team", c.team());
        if (c.company() != null) this.attributes.put("Company", c.company());
        if (c.brand() != null) this.attributes.put("Brand", c.brand());
        if (c.theme() != null) this.attributes.put("Theme", c.theme());
        if (c.variant() != null) this.attributes.put("Variant", c.variant());
        if (c.cardNumber() != null) this.attributes.put("Number", c.cardNumber());
        if (c.serialNumber() != null) this.attributes.put("Serial", c.serialNumber());
        if (c.printRun() != null) this.attributes.put("Print Run", String.valueOf(c.printRun()));
        if (c.packOdds() != null && !c.packOdds().isBlank()) {
            this.attributes.put("Pack Odds", c.packOdds());
            this.attributes.put("Ratio", c.packOdds());
        }
        if (c.gradingCompany() != null) this.attributes.put("Grading Co.", c.gradingCompany());
        if (c.grade() != null) this.attributes.put("Grade", c.grade());
        if (c.notes() != null) this.attributes.put("Notes", c.notes());

        String cert = c.certNumber() != null ? c.certNumber() : (c.popReport() != null ? c.popReport().certNumber() : null);
        this.certNumber = cert;
        if (cert != null && !cert.isBlank()) {
            this.attributes.put("Cert Number", cert);
            this.attributes.put("Cert #", cert);
        }

        this.estimatedValue = c.estimatedValue();
        this.lastSoldPrice = c.lastSoldPrice();
        this.lastSoldDate = c.lastSoldDate();
        this.purchasePrice = c.purchasePrice();
        this.beckettValue = c.beckettValue();
        if (c.beckettValue() != null) {
            this.attributes.put("Beckett Value", CardUtils.formatUsd(c.beckettValue()));
            this.attributes.put("BV", CardUtils.formatUsd(c.beckettValue()));
        }
        this.priceHistory = c.priceHistory() != null ? Collections.unmodifiableList(c.priceHistory()) : Collections.emptyList();

        if (c.popReport() != null) {
            this.popTotal = c.popReport().totalGraded() != null ? c.popReport().totalGraded() : c.popTotal();
            this.popHigher = c.popReport().popHigher() != null ? c.popReport().popHigher() : c.popHigher();
        } else {
            this.popTotal = c.popTotal();
            this.popHigher = c.popHigher();
        }

        String autoVal = c.isAutograph() ? "Yes" : "No";
        this.attributes.put("Autograph", autoVal);
        this.attributes.put("Auto", autoVal);
        this.attributes.put("isAutograph", autoVal);

        String memVal = c.isPatch() ? "Yes" : "No";
        this.attributes.put("Memorabilia", memVal);
        this.attributes.put("Game Used", memVal);
        this.attributes.put("Mem / Patch", memVal);

        String rkVal = c.isRookie() ? "Yes" : "No";
        this.attributes.put("Rookie", rkVal);

        String currentTeam = this.attributes.get("Team");
        if (!isValid(currentTeam)) {
            String player = this.attributes.get("Player");
            if (player != null && player.startsWith("Juwan Howard")) {
                String calculatedTeam = getTeamBySeason(this.attributes.get("Season"));
                this.attributes.put("Team", calculatedTeam);
            }
        }

        if (uniqueId != null && !uniqueId.isEmpty()) {
            this.stableId = uniqueId;
        } else {
            this.stableId = generateStableId(this.attributes);
        }

        calculatePaths(this.stableId);
    }

    private void calculatePaths(String uniqueId) {
        List<String> filenameTokens = new ArrayList<>();
        String pStr = attributes.get("Player");
        if (pStr != null && pStr.contains(",")) pStr = pStr.split(",")[0].trim();
        addIfPresent(filenameTokens, pStr);

        String tStr = attributes.get("Team");
        if (tStr != null && tStr.contains(",")) tStr = tStr.split(",")[0].trim();
        addIfPresent(filenameTokens, tStr);
        addIfPresent(filenameTokens, attributes.get("Season"));
        addIfPresent(filenameTokens, attributes.get("Company"));
        addIfPresent(filenameTokens, attributes.get("Brand"));
        addIfPresent(filenameTokens, attributes.get("Theme"));
        addIfPresent(filenameTokens, attributes.get("Variant"));
        addIfPresent(filenameTokens, attributes.get("Number"));

        String serial = attributes.get("Serial");
        if (!isValid(serial)) {
            serial = attributes.get("Serial/Print Run");
        }
        if (isValid(serial) && !serial.equals("0")) {
            String cleanSerial = serial.replace("#", "").replace("/", "-");
            filenameTokens.add("sn" + cleanSerial);
        }

        String gradingCo = attributes.get("Grading Co.");
        if (isValid(gradingCo)) filenameTokens.add(gradingCo);

        String grade = attributes.get("Grade");
        if (isValid(grade)) filenameTokens.add(grade);

        this.filenameBase = cleanFilename(String.join("-", filenameTokens)) + "-" + uniqueId;
        this.filename = this.filenameBase + ".html";
        String seasonRaw = attributes.get("Season");
        this.seasonFolder = isValid(seasonRaw) ? cleanFilename(seasonRaw) : "Unknown_Season";
        this.fullRelativePath = "cards/" + this.seasonFolder + "/" + this.filename;
    }

    public String get(String key) {
        return attributes.getOrDefault(key, "");
    }

    public boolean has(String key) {
        String val = attributes.get(key);
        return isValid(val);
    }

    public boolean isGraded() {
        return isValid(get("Grading Co.")) && isValid(get("Grade"));
    }

    public boolean isRookie() {
        return "Yes".equalsIgnoreCase(get("Rookie")) || (sourceJson != null && sourceJson.isRookie());
    }

    public boolean isAutograph() {
        return "Yes".equalsIgnoreCase(get("Autograph")) || (sourceJson != null && sourceJson.isAutograph());
    }

    public boolean isPatch() {
        return "Yes".equalsIgnoreCase(get("Memorabilia")) || "Yes".equalsIgnoreCase(get("Game Used"))
                || (sourceJson != null && sourceJson.isPatch());
    }

    public String getVerificationUrl() {
        if (certNumber != null && !certNumber.isBlank()) {
            return PopReport.getVerificationUrl(get("Grading Co."), certNumber);
        }
        return null;
    }

    /**
     * Returns the base image filename without unique stable ID suffix.
     */
    public String getRawImageBase() {
        if (filenameBase == null) return "card";
        int lastDash = filenameBase.lastIndexOf("-");
        return (lastDash > 0) ? filenameBase.substring(0, lastDash) : filenameBase;
    }

    /**
     * Returns the primary player name for multi-player or collection cards.
     */
    public String getPrimaryPlayer() {
        String raw = get("Player");
        if (raw == null || raw.trim().isEmpty()) return "Juwan Howard";
        return raw.contains(",") ? raw.split(",")[0].trim() : raw.trim();
    }

    /**
     * Checks if this card is serial-numbered matching Juwan Howard's primary jersey #5.
     */
    public boolean isJerseyNumberMatch() {
        String serial = get("Serial");
        if (!isValid(serial)) return false;
        String clean = PATTERN_LEADING_ZEROS.matcher(serial.trim().replace("#", "")).replaceFirst("");
        return clean.equals("5");
    }

    /**
     * Checks if this card is a 1-of-1 masterpiece or strictly limited to 1 copy.
     */
    public boolean isOneOfOne() {
        String printRun = get("Print Run");
        if ("1".equals(printRun)) return true;
        String serial = get("Serial");
        if (serial != null && (serial.equals("1/1") || serial.equals("1 of 1"))) return true;
        String variant = get("Variant").toLowerCase();
        return variant.contains("1/1") || variant.contains("masterpiece") || variant.contains("superfractor");
    }

    /**
     * Checks if serial number is the first printed (#01/xx) or last printed bookend.
     */
    public boolean isBookendSerial() {
        String serial = get("Serial");
        String printRun = get("Print Run");
        if (!isValid(serial) || !isValid(printRun)) return false;
        try {
            int s = Integer.parseInt(serial.replace("#", "").trim());
            int p = Integer.parseInt(printRun.trim());
            return s == 1 || s == p;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * Checks if card utilizes refractor, holofoil, chromium, or metallic diffraction technology.
     */
    public boolean isRefractorOrFoil() {
        String variant = get("Variant").toLowerCase();
        String brand = get("Brand").toLowerCase();
        String theme = get("Theme").toLowerCase();
        return variant.contains("refractor") || variant.contains("atomic") || variant.contains("superfractor")
                || variant.contains("prizm") || variant.contains("holo") || variant.contains("foil")
                || variant.contains("chrome") || variant.contains("spectra") || variant.contains("optic")
                || brand.contains("finest") || brand.contains("chrome") || theme.contains("refractor");
    }

    public static boolean isValid(String val) {
        return val != null && !val.trim().isEmpty() && !val.trim().equalsIgnoreCase("null") && !val.trim().equals("—") && !val.trim().equals("-");
    }

    public static void addIfPresent(List<String> list, String val) {
        if (isValid(val)) {
            list.add(val.trim());
        }
    }

    public static String cleanFilename(String name) {
        if (name == null) return "card";
        String s = PATTERN_CLEAN_PLAYER_QUOTES.matcher(name).replaceAll("");
        s = s.replace("/", "-").replace("&", "and").replace(" ", "-").replace(".", "-").replace("#", "");
        s = PATTERN_CLEAN_FILENAME_CHARS.matcher(s).replaceAll("");
        s = CardUtils.HYPHEN_RUNS.matcher(s).replaceAll("-");
        s = CardUtils.EDGE_HYPHENS.matcher(s).replaceAll("");
        return s.isEmpty() ? "card" : s;
    }

    public static String cleanPlayerName(String player) {
        if (player == null) return "Juwan Howard";
        String p = PATTERN_CLEAN_PLAYER_QUOTES.matcher(player).replaceAll("");
        return CardUtils.WHITESPACE_RUNS.matcher(p).replaceAll(" ").trim();
    }

    public static String getTeamBySeason(String season) {
        if (season == null) return "Washington Bullets";
        String s = season.trim().toLowerCase();
        if (s.contains("college")) return "Michigan Wolverines";
        if (s.contains("1994-95") || s.contains("1995-96") || s.contains("1996-97")) return "Washington Bullets";
        if (s.contains("1997-98") || s.contains("1998-99") || s.contains("1999-00") || s.contains("2000-01")) return "Washington Wizards";
        if (s.contains("2001-02") || s.contains("2002-03")) return "Dallas Mavericks";
        if (s.contains("2003-04")) return "Orlando Magic";
        if (s.contains("2004-05") || s.contains("2005-06") || s.contains("2006-07")) return "Houston Rockets";
        if (s.contains("2007-08")) return "Dallas Mavericks";
        if (s.contains("2008-09")) return "Charlotte Bobcats";
        if (s.contains("2009-10")) return "Portland Trail Blazers";
        if (s.contains("2010-11") || s.contains("2011-12") || s.contains("2012-13")) return "Miami Heat";
        return "Washington Wizards";
    }

    public static String generateStableId(Map<String, String> attributes) {
        String[] relevantKeys = {
                "Player", "Team", "Season", "Company", "Brand",
                "Theme", "Variant", "Number", "Serial", "Print Run",
                "Serial/Print Run", "Grade"
        };

        StringBuilder sb = new StringBuilder();
        for (String key : relevantKeys) {
            String val = attributes.getOrDefault(key, "").trim();
            if (key.equals("Player") || key.equals("Team")) {
                if (val.contains(",")) val = val.split(",")[0].trim();
            }
            if (!val.isEmpty() && !val.equals("0")) {
                sb.append(key).append(":").append(val).append("|");
            }
        }

        // First 4 bytes (8 hex chars) of the MD5 digest - URL-stability critical, do not change.
        return HashUtils.md5Hex(sb.toString()).substring(0, 8);
    }
}
