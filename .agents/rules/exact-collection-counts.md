---
trigger: glob
globs: "content/json/cards.json,content/json/baseball.json,content/json/flawless.json,content/json/panini.json,content/json/wantlist.json,src/main/resources/templates/index.ftlh,src/main/resources/templates/collection-overview.ftlh,src/main/resources/pwa/manifest.json,src/main/resources/opensearch.xml,**/StaticPageGenerator.java,**/FileGenerator.java,**/SitemapGenerator.java"
description: "Require exact, specific collection card counts across pages, metadata, and static manifests whenever cards are added or removed."
---

# Exact Collection Counts Rule

Always use exact, specific card counts across the home page, collection pages, SEO metadata, JSON-LD, and static manifests.

## Rules
- **Never** use vague or approximate phrasing such as `"1,000+"`, `"over a thousand"`, `"around 1,000"`, `"over 1,000"`, or `"hundreds of"` when stating collection sizes.
- **Keep HTML pages dynamic:** `index.html`, `Juwan-Howard-Collection.html`, `sitemap.html`, and `llms.txt` must compute their counts directly from the JSON datasets via `CardStatsService`, `StaticPageGenerator.buildHomeStats(...)`, `FileGenerator`, and `SitemapGenerator` so every build stays exact automatically.
- **Update static manifests whenever cards change:** Whenever any card is added to or removed from `content/json/cards.json`, `baseball.json`, `flawless.json`, `panini.json`, or `wantlist.json`, immediately recalculate and update every static non-templated file carrying card counts—specifically:
  - [`src/main/resources/pwa/manifest.json`](../../src/main/resources/pwa/manifest.json) (`description`)
  - [`src/main/resources/opensearch.xml`](../../src/main/resources/opensearch.xml) (`<Description>`)
  - Any static prose or fallback values referencing card counts.
- Counts for the main Juwan Howard collection must match the **deduplicated** count produced by `FileGenerator.getCachedCards()` (currently `1,392` unique cards across `32` seasons, `58` One-of-One cards, `211` autographs, `4` PMGs).

## Verification
- Run `HtmlSnapshotTest` (especially `testExactCollectionCountsWithoutVaguePhrasing`) and `StaticPageGeneratorTest` to confirm zero vague phrasing and exact count parity across generated HTML and static manifests.
