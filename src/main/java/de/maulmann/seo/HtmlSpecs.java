package de.maulmann.seo;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

/** Reads values from the {@code th.specs-th / td.specs-td} specification table of a generated card page. */
final class HtmlSpecs {

    private HtmlSpecs() {}

    static String getSpecValue(Document doc, String specName) {
        if (doc == null) return "";
        Elements rows = doc.select("tr");
        for (Element row : rows) {
            Element th = row.selectFirst("th.specs-th");
            if (th != null && th.text().trim().equalsIgnoreCase(specName)) {
                Element td = row.selectFirst("td.specs-td");
                if (td != null) {
                    return td.text().trim();
                }
            }
        }
        return "";
    }
}
