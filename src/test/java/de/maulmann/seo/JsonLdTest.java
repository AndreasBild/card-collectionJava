package de.maulmann.seo;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("JsonLd")
class JsonLdTest {

    private static final ObjectMapper READER = new ObjectMapper();

    @Test
    @DisplayName("hostile text can never break out of the script block, and parses back to the identical string")
    void escapesHtmlBreakoutAndRoundTrips() throws Exception {
        String hostile = "</script><script>alert(1)</script><!-- \"quoted\" \\ back\nline \u2028 sep";
        ObjectNode node = JsonLd.object();
        node.put("name", hostile);

        String html = JsonLd.script(JsonLd.LD_JSON_OPEN, node);

        String body = html.substring(JsonLd.LD_JSON_OPEN.length(), html.lastIndexOf("</script>"));
        assertFalse(body.contains("<"), "no raw '<' may appear inside the script body: " + body);
        assertFalse(body.contains("\u2028"));
        assertEquals(hostile, READER.readTree(body).get("name").asText(), "must round-trip exactly");
        assertTrue(html.endsWith("</script>\n"));
        assertEquals(1, html.split("</script>", -1).length - 1, "exactly one closing tag");
    }

    @Test
    @DisplayName("output uses LF, two-space indent and a space after the colon")
    void stableLayout() {
        ObjectNode node = JsonLd.object();
        node.put("a", "x");
        node.putArray("list").add("one").add("two");

        String json = JsonLd.toJson(node);

        assertEquals("{\n  \"a\": \"x\",\n  \"list\": [\n    \"one\",\n    \"two\"\n  ]\n}", json);
        assertFalse(json.contains("\r"));
    }

    @Test
    @DisplayName("non-ASCII text is written as-is, not escaped")
    void keepsUnicode() {
        ObjectNode node = JsonLd.object();
        node.put("n", "café – Mauli");
        assertTrue(JsonLd.toJson(node).contains("café – Mauli"));
    }

    @Test
    @DisplayName("aggregateRating rounds to one decimal and writes a plain number")
    void aggregateRating() throws Exception {
        JsonNode r = READER.readTree(JsonLd.toJson(JsonLd.aggregateRating(4.84, 10)));
        assertEquals("AggregateRating", r.get("@type").asText());
        assertEquals(4.8, r.get("ratingValue").asDouble(), 1e-9);
        assertEquals(10, r.get("reviewCount").asLong());
        assertTrue(JsonLd.toJson(JsonLd.aggregateRating(5.0, 1)).contains("\"ratingValue\": 5.0"));
    }

    @Test
    @DisplayName("breadcrumb omits item for blank links, numbers positions from 1 and tolerates a null id")
    void breadcrumb() throws Exception {
        List<Map<String, String>> items = List.of(
                Map.of("name", "Home", "link", "https://x/index.html"), Map.of("name", "Card", "link", ""));

        JsonNode b = READER.readTree(JsonLd.toJson(JsonLd.breadcrumb(items, null)));

        assertFalse(b.has("@id"));
        assertEquals("BreadcrumbList", b.get("@type").asText());
        assertEquals(1, b.get("itemListElement").get(0).get("position").asInt());
        assertEquals("https://x/index.html", b.get("itemListElement").get(0).get("item").asText());
        assertEquals(2, b.get("itemListElement").get(1).get("position").asInt());
        assertFalse(b.get("itemListElement").get(1).has("item"));
    }

    @Test
    @DisplayName("graph wraps nodes under @context/@graph and keeps their order")
    void graphKeepsOrder() throws Exception {
        ObjectNode a = JsonLd.object();
        a.put("@type", "A");
        ObjectNode b = JsonLd.object();
        b.put("@type", "B");

        JsonNode doc = READER.readTree(JsonLd.toJson(JsonLd.graph(a, b)));

        assertEquals("https://schema.org", doc.get("@context").asText());
        assertEquals(2, doc.get("@graph").size());
        assertEquals("A", doc.get("@graph").get(0).get("@type").asText());
        assertEquals("B", doc.get("@graph").get(1).get("@type").asText());
    }

    @Test
    @DisplayName("itemList numbers entries from 1 and an empty list still reports numberOfItems")
    void itemList() throws Exception {
        ObjectNode list = JsonLd.itemList("Cards List", 2);
        JsonLd.addListItem(list.putArray("itemListElement"), 1, "First", "https://x/1");
        JsonLd.addListItem(list.withArray("itemListElement"), 2, "Second", "https://x/2");

        JsonNode parsed = READER.readTree(JsonLd.toJson(list));
        assertEquals("ItemList", parsed.get("@type").asText());
        assertEquals(2, parsed.get("numberOfItems").asInt());
        assertEquals(2, parsed.get("itemListElement").get(1).get("position").asInt());
        assertEquals("https://x/2", parsed.get("itemListElement").get(1).get("url").asText());

        JsonNode empty = READER.readTree(JsonLd.toJson(JsonLd.itemList("Empty", 0)));
        assertEquals(0, empty.get("numberOfItems").asInt());
        assertFalse(empty.has("itemListElement"));
    }

    @Test
    @DisplayName("person omits url when null and never emits a null name")
    void person() throws Exception {
        JsonNode p = READER.readTree(JsonLd.toJson(JsonLd.person("Mauli", null)));
        assertEquals("Person", p.get("@type").asText());
        assertFalse(p.has("url"));
        assertEquals("", READER.readTree(JsonLd.toJson(JsonLd.person(null, "https://x"))).get("name").asText());
    }

    @Test
    @DisplayName("parse tolerates blank and malformed input and returns null instead of throwing")
    void parseIsLenient() {
        assertNull(JsonLd.parse(null));
        assertNull(JsonLd.parse("   "));
        assertNull(JsonLd.parse("{\"a\": "));
        assertNotNull(JsonLd.parse("{\"@type\":\"FAQPage\"}"));
    }

    @Test
    @DisplayName("an embedded, parsed FAQ node can never inject markup into the page JSON-LD")
    void embeddedParsedNodeIsEscaped() {
        JsonNode faq = JsonLd.parse("{\"@type\":\"FAQPage\",\"name\":\"</script><b>x</b>\"}");
        String html = JsonLd.scriptBlock(JsonLd.LD_JSON_OPEN, JsonLd.graph(faq));
        String body = html.substring(JsonLd.LD_JSON_OPEN.length(), html.lastIndexOf("</script>"));
        assertFalse(body.contains("<"), body);
        assertTrue(html.endsWith("</script>"));
        assertFalse(html.endsWith("\n"), "scriptBlock supplies no trailing newline");
    }

    @Test
    @DisplayName("isProduct and parseObject read the parsed @type, not the text layout")
    void productDetectionIsLayoutIndependent() {
        assertTrue(JsonLd.isProduct("{\"@type\":\"Product\"}"));
        assertTrue(JsonLd.isProduct("{\n   \"@context\" : \"x\",\n \"@type\"   :   \"Product\"\n}"));
        assertFalse(JsonLd.isProduct("{\"@type\":\"ItemPage\"}"));
        assertFalse(JsonLd.isProduct("{\"@graph\":[{\"@type\":\"Product\"}]}"), "only the root @type counts");
        assertFalse(JsonLd.isProduct("not json"));
        assertFalse(JsonLd.isProduct("[1,2]"));
        assertNull(JsonLd.parseObject("{broken"));
    }
}
