package de.maulmann.seo;


import de.maulmann.core.CardUtils;
import de.maulmann.seo.SitemapGenerator.ChildSitemapInfo;
import de.maulmann.seo.SitemapGenerator.ImageEntry;
import de.maulmann.seo.SitemapGenerator.SitemapUrlEntry;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * Writes the XML sitemap files: the per-group {@code <urlset>} sub-sitemaps (with Google image extensions)
 * and the root {@code <sitemapindex>}.
 *
 * <p>Extracted from {@link SitemapGenerator}; the XML layout (indentation, element order, trailing newline
 * behaviour) is byte-for-byte unchanged because search engines and the output diff both depend on it.
 */
final class SitemapXmlWriter {

    private static final String BASE_URL = CardUtils.BASE_URL;
    private static final String OUTPUT_DIR = "output";

    private SitemapXmlWriter() {}

    /** Writes one {@code <urlset>} file and reports the newest {@code lastmod} it contains. */
    static ChildSitemapInfo writeSubSitemap(String fileName, List<SitemapUrlEntry> entries) throws IOException {
        Path file = Paths.get(OUTPUT_DIR, fileName);
        String maxLastMod = "1970-01-01";

        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writer.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
            writer.write("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\"\n");
            writer.write("        xmlns:image=\"http://www.google.com/schemas/sitemap-image/1.1\">\n");

            for (SitemapUrlEntry entry : entries) {
                if (entry.lastModDate().compareTo(maxLastMod) > 0) {
                    maxLastMod = entry.lastModDate();
                }

                writer.write("  <url>\n");
                writer.write("    <loc>" + CardUtils.escapeXml(entry.loc()) + "</loc>\n");
                writer.write("    <lastmod>" + entry.lastModDate() + "</lastmod>\n");
                writer.write("    <changefreq>" + entry.changeFreq() + "</changefreq>\n");
                writer.write("    <priority>" + entry.priority() + "</priority>\n");

                for (ImageEntry img : entry.images()) {
                    writer.write("    <image:image>\n");
                    writer.write("      <image:loc>" + CardUtils.escapeXml(img.loc()) + "</image:loc>\n");
                    if (img.title() != null && !img.title().trim().isEmpty()) {
                        writer.write("      <image:title>" + CardUtils.escapeXml(img.title().trim()) + "</image:title>\n");
                    }
                    if (img.caption() != null && !img.caption().trim().isEmpty()) {
                        writer.write("      <image:caption>" + CardUtils.escapeXml(img.caption().trim()) + "</image:caption>\n");
                    }
                    writer.write("    </image:image>\n");
                }

                writer.write("  </url>\n");
            }

            writer.write("</urlset>");
        }

        return new ChildSitemapInfo(fileName, maxLastMod);
    }

    /** Writes the root {@code <sitemapindex>} referencing every child sitemap. */
    static void writeSitemapIndex(String indexFileName, List<ChildSitemapInfo> childSitemaps) throws IOException {
        Path indexFile = Paths.get(OUTPUT_DIR, indexFileName);

        try (BufferedWriter writer = Files.newBufferedWriter(indexFile, StandardCharsets.UTF_8)) {
            writer.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
            writer.write("<sitemapindex xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");

            for (ChildSitemapInfo info : childSitemaps) {
                writer.write("  <sitemap>\n");
                writer.write("    <loc>" + BASE_URL + "/" + info.fileName() + "</loc>\n");
                writer.write("    <lastmod>" + info.maxLastMod() + "</lastmod>\n");
                writer.write("  </sitemap>\n");
            }

            writer.write("</sitemapindex>");
        }
    }
}
