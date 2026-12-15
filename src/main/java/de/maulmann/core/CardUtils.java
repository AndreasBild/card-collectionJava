package de.maulmann.core;

import freemarker.template.Configuration;
import freemarker.template.TemplateExceptionHandler;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Centralized utility methods for HTML/JSON escaping and common string operations.
 * Eliminates duplication across FileGenerator, SharedTemplates, CardPageGenerator, and CardSchemaGenerator.
 */
public final class CardUtils {

    /** Shared base URL — used by CardPageGenerator, CardSchemaGenerator, FileGenerator, SitemapGenerator. */
    public static final String BASE_URL = "https://www.maulmann.de";

    /** Canonical default preview image relative path. */
    public static final String DEFAULT_IMAGE = "images/1997-98/Juwan-Howard-Washington-Bullets-1997-98-Fleer-Fleer-Metal-Universe-Base-Set-Precious-Metal-Gems-Green-33-PMG-sn7-front.avif";

    private static final NumberFormat USD_FORMAT = NumberFormat.getCurrencyInstance(Locale.US);

    private static final SimpleLazyConstant<Configuration> FM_CONFIG = SimpleLazyConstant.of(() -> {
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_34);
        cfg.setClassForTemplateLoading(CardUtils.class, "/templates");
        cfg.setDefaultEncoding("UTF-8");
        cfg.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        return cfg;
    });

    /** Shared precompiled patterns (stateless and thread-safe). */
    public static final Pattern WHITESPACE_RUNS = Pattern.compile("\\s+");
    public static final Pattern HYPHEN_RUNS = Pattern.compile("-+");
    public static final Pattern EDGE_HYPHENS = Pattern.compile("^-|-$");

    private CardUtils() {}

    /** Returns the shared FreeMarker Configuration singleton. */
    public static Configuration getFreeMarkerConfig() {
        return FM_CONFIG.get();
    }

    /**
     * Escapes a string for safe inclusion in HTML content and attributes.
     * Handles already-escaped input by first unescaping, then re-escaping cleanly.
     */
    public static String escapeHtml(String text) {
        if (text == null) return "";
        // First unescape any already-escaped entities to avoid double-encoding
        String unescaped = text.replace("&quot;", "\"")
                               .replace("&amp;", "&")
                               .replace("&#39;", "'")
                               .replace("&lt;", "<")
                               .replace("&gt;", ">");
        // Then escape cleanly
        return unescaped.replace("&", "&amp;")
                        .replace("<", "&lt;")
                        .replace(">", "&gt;")
                        .replace("\"", "&quot;")
                        .replace("'", "&#39;");
    }

    /**
     * Escapes a string for safe inclusion in JSON string values.
     */
    public static String escapeJson(String text) {
        if (text == null) return "";
        // Fast path: the vast majority of values need no escaping, so avoid any allocation.
        int firstSpecial = -1;
        for (int i = 0; i < text.length(); i++) {
            if (needsJsonEscape(text.charAt(i))) {
                firstSpecial = i;
                break;
            }
        }
        if (firstSpecial < 0) return text;

        StringBuilder sb = new StringBuilder(text.length() + 16).append(text, 0, firstSpecial);
        for (int i = firstSpecial; i < text.length(); i++) {
            char ch = text.charAt(i);
            switch (ch) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (needsJsonEscape(ch)) {
                        sb.append("\\u").append(String.format("%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
                }
            }
        }
        return sb.toString();
    }

    /**
     * Characters that must be escaped in a JSON string, plus those that are dangerous when the JSON is
     * embedded in an HTML {@code <script>} block: {@code <} (prevents {@code </script>} and {@code <!--}
     * breakout, emitted as {@code \u003c}, which is still valid JSON) and U+2028/U+2029 (line terminators).
     */
    private static boolean needsJsonEscape(char ch) {
        return ch == '\\' || ch == '"' || ch < 0x20 || ch == '<' || ch == '\u2028' || ch == '\u2029';
    }

    /**
     * Escapes a string for safe inclusion in XML text and attribute values (sitemaps, RSS, SVG).
     */
    public static String escapeXml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                   .replace("<", "&lt;")
                   .replace(">", "&gt;")
                   .replace("\"", "&quot;")
                   .replace("'", "&apos;");
    }

    private static final Pattern COMMA_PATTERN = Pattern.compile("\\s*,\\s*");

    /**
     * Replaces comma-separated values with " / " delimiters for display.
     * Used by CardPageGenerator and CardSchemaGenerator.
     */
    public static String formatMulti(String val) {
        if (val == null) return "";
        return COMMA_PATTERN.matcher(val).replaceAll(" / ");
    }

    /**
     * Validates a string for HTML display purposes.
     * Rejects null, blank, "0", "-", and "—" (em-dash).
     */
    public static boolean isValidForDisplay(String value) {
        return value != null && !value.trim().isEmpty()
                && !value.equals("0") && !value.equals("-") && !value.equals("—");
    }

    /**
     * Validates a string for JSON-LD schema purposes.
     * Rejects null, blank, the literal string "null" (case-insensitive), and "-".
     */
    public static boolean isValidForSchema(String str) {
        return str != null && !str.trim().isEmpty()
                && !str.equalsIgnoreCase("null") && !str.equals("-");
    }

    private static final Pattern CARD_NUMBER_PATTERN = Pattern.compile("#([A-Za-z0-9\\-]+)");
    private static final Pattern YEAR_PATTERN = Pattern.compile("\\b(19\\d\\d|20\\d\\d)\\b");

    /**
     * Extracts card number from title or text with '#' prefix (e.g. "#33" -> "33").
     */
    public static String extractCardNumber(String text) {
        if (text == null) return null;
        Matcher m = CARD_NUMBER_PATTERN.matcher(text);
        return m.find() ? m.group(1) : null;
    }

    /**
     * Extracts 4-digit year from title or text (e.g. "1997-98 Fleer" -> "1997").
     */
    public static String extractYear(String text) {
        if (text == null) return null;
        Matcher m = YEAR_PATTERN.matcher(text);
        return m.find() ? m.group(1) : null;
    }

    /** Formats a USD amount for display, returning an em-dash when null. */
    public static String formatUsd(Double amount) {
        if (amount == null) return "—";
        synchronized (USD_FORMAT) {
            return USD_FORMAT.format(amount);
        }
    }
}
