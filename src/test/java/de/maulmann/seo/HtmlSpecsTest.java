package de.maulmann.seo;

import static org.junit.jupiter.api.Assertions.*;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("HtmlSpecs")
class HtmlSpecsTest {

    private static final Document DOC = Jsoup.parse("""
            <table>
              <tr><th class="specs-th">Brand</th><td class="specs-td"> Fleer Metal </td></tr>
              <tr><th class="specs-th">Card Number</th><td class="specs-td">33</td></tr>
              <tr><th class="other">Ignored</th><td class="specs-td">x</td></tr>
            </table>
            """);

    @Test
    @DisplayName("reads a spec value case-insensitively and trims it")
    void readsValue() {
        assertEquals("Fleer Metal", HtmlSpecs.getSpecValue(DOC, "brand"));
        assertEquals("33", HtmlSpecs.getSpecValue(DOC, "Card Number"));
    }

    @Test
    @DisplayName("returns empty string for unknown spec, non-spec header and null document")
    void missingValuesAreEmpty() {
        assertEquals("", HtmlSpecs.getSpecValue(DOC, "Variant"));
        assertEquals("", HtmlSpecs.getSpecValue(DOC, "Ignored"));
        assertEquals("", HtmlSpecs.getSpecValue(null, "Brand"));
    }
}
