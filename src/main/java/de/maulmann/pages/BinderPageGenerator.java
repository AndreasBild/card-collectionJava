package de.maulmann.pages;


import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import de.maulmann.core.CardUtils;
import de.maulmann.core.SharedTemplates;
import de.maulmann.core.TimestampTracker;
import de.maulmann.media.CardImageResolver;
import de.maulmann.model.CardData;
import de.maulmann.model.CardJson;
import de.maulmann.model.CardStatsService;
import de.maulmann.seo.JsonLd;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Gatherers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Specialized generator for the 3D Collector's 9-Pocket digital binder page.
 */
public class BinderPageGenerator {

    private static final Logger log = LoggerFactory.getLogger(BinderPageGenerator.class);
    private static final String BASE_URL = CardUtils.BASE_URL;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static void buildBinderPage(List<CardJson> allCards, TimestampTracker timestampTracker, String pathOutput) {
        try {
            log.info("Building binder.html (3D Collector's 9-Pocket Binder View)...");
            Map<String, Object> data = SharedTemplates.createBaseData(
                    "3D Collector's 9-Pocket Binder | Juwan Howard Private Vault",
                    "Flip through the complete Juwan Howard card collection in an interactive 3D 9-Pocket Ultra-PRO style digital binder.",
                    "binder.html", "binder", "");

            List<Map<String, String>> bcItems = new ArrayList<>();
            bcItems.add(Map.of("name", "Home", "link", "index.html"));
            bcItems.add(Map.of("name", "3D Binder", "link", ""));
            data.put("breadcrumbHtml", SharedTemplates.getBreadcrumb(bcItems));

            Path outDir = Paths.get(pathOutput);

            // Transform cards into structured binder slot items
            List<Map<String, Object>> binderCardItems = new ArrayList<>();
            for (CardJson c : allCards) {
                CardData cd = CardPageGenerator.computeCardData(c);
                Map<String, Object> item = new HashMap<>();
                item.put("id", c.id() != null ? c.id() : cd.filenameBase);
                item.put("player", c.player() != null ? c.player() : "");
                item.put("season", c.season() != null ? c.season() : "");
                item.put("brand", c.brand() != null ? c.brand() : "");
                item.put("variant", c.variant() != null ? c.variant() : "Base");
                item.put("cardNumber", c.cardNumber() != null ? c.cardNumber() : "");
                item.put("serial", CardStatsService.formatSerialAndPrintRun(c.serialNumber(), c.printRun(), ""));
                item.put("url", cd.fullRelativePath.replace("../../", ""));
                item.put("title", c.player() + " " + c.season() + " " + c.brand() + " " + (c.variant() != null ? c.variant() : "") + " #" + c.cardNumber());

                String rawImageBase = cd.filenameBase.contains("-") ? cd.filenameBase.substring(0, cd.filenameBase.lastIndexOf("-")) : cd.filenameBase;
                String imageBaseName = CardPageGenerator.resolveDiskImageBase(cd.seasonFolder, rawImageBase, cd);
                String frontBase = "images/" + cd.seasonFolder + "/" + imageBaseName + "-front";
                String backBase = "images/" + cd.seasonFolder + "/" + imageBaseName + "-back";

                boolean hasFrontScan = CardImageResolver.scanExistsForOutputDir(outDir, cd.seasonFolder, imageBaseName, "front");
                boolean hasBackScan = CardImageResolver.scanExistsForOutputDir(outDir, cd.seasonFolder, imageBaseName, "back");
                item.put("hasFrontScan", hasFrontScan);
                item.put("hasBackScan", hasBackScan);
                item.put("frontImg", hasFrontScan ? frontBase + "-400w.avif" : "");
                item.put("frontImgFallback", hasFrontScan ? frontBase + "-400w.avif" : "");
                item.put("backImg", hasBackScan ? backBase + "-400w.avif" : "");
                item.put("backImgFallback", hasBackScan ? backBase + "-400w.avif" : "");

                boolean isFrontLandscape = hasFrontScan && CardPageGenerator.isImageLandscape(cd.seasonFolder, imageBaseName, "front");
                boolean isBackLandscape = hasBackScan && CardPageGenerator.isImageLandscape(cd.seasonFolder, imageBaseName, "back");
                item.put("isFrontLandscape", isFrontLandscape);
                item.put("isBackLandscape", isBackLandscape);
                item.put("frontOrientationClass", isFrontLandscape ? "is-landscape" : "is-portrait");
                item.put("backOrientationClass", isBackLandscape ? "is-landscape" : "is-portrait");
                item.put("frontWidth", isFrontLandscape ? 400 : 286);
                item.put("frontHeight", isFrontLandscape ? 286 : 400);
                item.put("backWidth", isBackLandscape ? 400 : 286);
                item.put("backHeight", isBackLandscape ? 286 : 400);

                // Attributes
                boolean is1of1 = (c.printRun() != null && c.printRun() == 1) || (c.serialNumber() != null && c.serialNumber().trim().equals("1/1"));
                boolean isAuto = c.isAutograph();
                boolean isPatch = c.isPatch();
                boolean isRookie = c.isRookie();
                item.put("is1of1", is1of1);
                item.put("isAuto", isAuto);
                item.put("isPatch", isPatch);
                item.put("isRookie", isRookie);

                binderCardItems.add(item);
            }

            // Write compact JSON dataset for client-side pagination (keeps binder.html tiny & fast)
            ArrayNode binderJson = MAPPER.createArrayNode();
            for (Map<String, Object> item : binderCardItems) {
                ObjectNode node = binderJson.addObject();
                node.put("t", (String) item.get("title"));
                node.put("s", (String) item.get("season"));
                node.put("b", (String) item.get("brand"));
                node.put("v", (String) item.get("variant"));
                node.put("n", (String) item.get("serial"));
                node.put("u", (String) item.get("url"));
                node.put("f", (String) item.get("frontImg"));
                node.put("k", (String) item.get("backImg"));
                node.put("fl", Boolean.TRUE.equals(item.get("isFrontLandscape")));
                node.put("bl", Boolean.TRUE.equals(item.get("isBackLandscape")));
                if (Boolean.TRUE.equals(item.get("is1of1"))) node.put("o", true);
                if (Boolean.TRUE.equals(item.get("isAuto"))) node.put("a", true);
                if (Boolean.TRUE.equals(item.get("isPatch"))) node.put("p", true);
                if (Boolean.TRUE.equals(item.get("isRookie"))) node.put("r", true);
            }
            Files.createDirectories(outDir);
            Files.writeString(outDir.resolve("binder-data.json"), MAPPER.writeValueAsString(binderJson), StandardCharsets.UTF_8);

            // Chunk cards into 9-card pages (3x3 grid) using Java Stream Gatherers, SSR page 1 only
            final int POCKETS_PER_PAGE = 9;
            List<List<Map<String, Object>>> binderPages = binderCardItems.stream()
                    .gather(Gatherers.windowFixed(POCKETS_PER_PAGE))
                    .map(page -> {
                        List<Map<String, Object>> slots = new ArrayList<>(page);
                        while (slots.size() < POCKETS_PER_PAGE) {
                            Map<String, Object> emptySlot = new HashMap<>();
                            emptySlot.put("isEmpty", true);
                            slots.add(emptySlot);
                        }
                        return slots;
                    })
                    .toList();

            List<Map<String, Object>> firstPageSlots = binderPages.isEmpty() ? List.of() : binderPages.getFirst();
            data.put("firstPageSlots", firstPageSlots);
            data.put("totalCards", binderCardItems.size());
            data.put("totalPages", Math.max(1, binderPages.size()));
            data.put("buildId", SharedTemplates.getBuildId());

            List<Map<String, String>> schemaBcItems = new ArrayList<>();
            schemaBcItems.add(Map.of("name", "Home", "link", BASE_URL + "/"));
            schemaBcItems.add(Map.of("name", "3D Binder", "link", BASE_URL + "/binder.html"));

            ObjectNode binderPage = JsonLd.object();
            binderPage.put("@type", "CollectionPage");
            binderPage.put("@id", BASE_URL + "/binder.html");
            binderPage.put("name", "Juwan Howard 3D 9-Pocket Binder View");
            binderPage.put("description", "Flip through the complete Juwan Howard card collection in an interactive 3D 9-Pocket Ultra-PRO style digital binder.");
            binderPage.set("publisher", JsonLd.person("Mauli Maulmann", null));
            ObjectNode partOf = binderPage.putObject("isPartOf");
            partOf.put("@type", "WebSite");
            partOf.put("name", "Maulmann Trading Cards");
            partOf.put("url", BASE_URL);

            String binderJsonLd = JsonLd.scriptBlock(
                    JsonLd.LD_JSON_OPEN,
                    JsonLd.graph(JsonLd.breadcrumb(schemaBcItems, BASE_URL + "/binder.html#breadcrumb"), binderPage));
            data.put("jsonLd", binderJsonLd);

            FileGenerator.processTemplate("binder.ftlh", data, pathOutput + "binder.html");
        } catch (Exception e) {
            log.error("Error generating binder page: {}", e.getMessage(), e);
        }
    }
}
