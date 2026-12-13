package de.maulmann;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds and serialises Schema.org JSON-LD as Jackson trees instead of concatenated strings.
 *
 * <p>Why: string-built JSON made it possible to emit invalid documents (a missing quote, comma or even a
 * missing closing {@code </script>}) without any compiler or test noticing, and every value had to be escaped by
 * hand. A tree is serialised by a JSON library, so the output is valid by construction, and values are escaped
 * in exactly one place.
 *
 * <p>Embedding in HTML: JSON-LD lives inside a {@code <script>} element, so {@code <} is written as the JSON
 * escape {@code \u003c} (prevents {@code </script>} / {@code <!--} breakout) and U+2028/U+2029 are escaped too.
 * All of these are plain JSON escapes, so parsers read back the identical string.
 */
final class JsonLd {

    /** Opening tag for a script block that crawlers read as structured data. */
    static final String LD_JSON_OPEN = "<script type=\"application/ld+json\">";

    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.WRITE_BIGDECIMAL_AS_PLAIN);

    /**
     * Two-space indent, LF line endings on every platform, {@code "key": value} spacing, one array element per line.
     * {@code DefaultPrettyPrinter} is instantiated per call by {@link ObjectWriter}, so this is thread-safe for the
     * virtual-thread page generation.
     */
    private static final ObjectWriter WRITER = MAPPER.writer(buildPrinter());

    private static final String LS = String.valueOf((char) 0x2028);
    private static final String PS = String.valueOf((char) 0x2029);

    private JsonLd() {}

    private static DefaultPrettyPrinter buildPrinter() {
        DefaultIndenter indenter = new DefaultIndenter("  ", "\n");
        DefaultPrettyPrinter printer = new DefaultPrettyPrinter()
                .withSeparators(Separators.createDefaultInstance()
                        .withObjectFieldValueSpacing(Separators.Spacing.AFTER));
        printer.indentObjectsWith(indenter);
        printer.indentArraysWith(indenter);
        return printer;
    }

    static ObjectNode object() {
        return MAPPER.createObjectNode();
    }

    static ArrayNode array() {
        return MAPPER.createArrayNode();
    }

    /** Null-safe string value (a missing attribute is an empty string, as the previous hand-built JSON did). */
    static String s(String value) {
        return value == null ? "" : value;
    }

    /** Serialises a tree to HTML-safe pretty JSON (no trailing newline). */
    static String toJson(JsonNode node) {
        try {
            return WRITER.writeValueAsString(node)
                    .replace("<", "\\u003c")
                    .replace(LS, "\\u2028")
                    .replace(PS, "\\u2029");
        } catch (JsonProcessingException e) {
            // Trees built from strings and numbers cannot fail to serialise; this would be a programming error.
            throw new IllegalStateException("Could not serialise JSON-LD", e);
        }
    }

    /** {@code openingTag} + JSON + closing tag, each on its own line, ready to drop into a template. */
    static String script(String openingTag, JsonNode node) {
        return openingTag + "\n" + toJson(node) + "\n</script>\n";
    }

    /** Parses a JSON object; returns {@code null} if the text is not a JSON object. */
    static ObjectNode parseObject(String json) {
        try {
            JsonNode node = MAPPER.readTree(json);
            return node instanceof ObjectNode obj ? obj : null;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    /** True if the JSON object's own {@code @type} is {@code Product}. */
    static boolean isProduct(String json) {
        ObjectNode root = parseObject(json);
        return root != null && "Product".equals(root.path("@type").asText());
    }

    /** Schema.org {@code AggregateRating}; the value is rounded to one decimal exactly like the old {@code %.1f}. */
    static ObjectNode aggregateRating(double averageRating, long ratingCount) {
        ObjectNode rating = object();
        rating.put("@type", "AggregateRating");
        rating.put("ratingValue", new BigDecimal(String.format(Locale.US, "%.1f", averageRating)));
        rating.put("reviewCount", ratingCount);
        return rating;
    }

    /** Schema.org {@code BreadcrumbList}; items carry {@code name} and an optional {@code link}. */
    static ObjectNode breadcrumb(List<Map<String, String>> items, String id) {
        ObjectNode list = object();
        list.put("@type", "BreadcrumbList");
        if (id != null && !id.isEmpty()) {
            list.put("@id", id);
        }
        list.put("name", "Breadcrumbs");
        ArrayNode elements = list.putArray("itemListElement");
        for (int i = 0; i < items.size(); i++) {
            Map<String, String> item = items.get(i);
            ObjectNode element = elements.addObject();
            element.put("@type", "ListItem");
            element.put("position", i + 1);
            element.put("name", s(item.get("name")));
            String link = item.get("link");
            if (link != null && !link.isEmpty()) {
                element.put("item", link);
            }
        }
        return list;
    }
}
