# Backend & Pipeline Invariants (`src/main/java/de/maulmann/AGENTS.md`)

## 1. Java 27 & Concurrency Standards
- **Preview & Linting:** Compile and test strictly with Java 27 `--enable-preview` and `-Xlint:all`.
- **Virtual Threads:** Use `Executors.newVirtualThreadPerTaskExecutor()` for concurrent file I/O, AVIF encoding, compression, and remote API calls.
- **Data Modeling & Hot Paths:** Use immutable `record` types (`CardJson`, `PricePoint`, `PopReport`, `MarketDataEntry`, `BeckettValueEntry`, `ValuationOverride`; `CardData` is a domain class), sealed interfaces, and pattern matching (`switch` / `instanceof`). Avoid temporary object allocations inside 10,000+ card rendering loops; prefer primitive streams (`IntStream`, `LongStream`).
- **Formatting:** Enforce Spotless formatting (unused imports, import order, trailing whitespace, final newline) and 4-space indentation (`.editorconfig`) via `./mvnw spotless:check` / `./mvnw spotless:apply`.

## 2. URL Stability & Domain Integrity
- **Immutable Card URLs:** Never alter the output of [`CardData.generateStableId`](model/CardData.java) (first 8 hex chars of MD5 over `relevantKeys` in exact order and `key:value|` format). Never add new fields to `relevantKeys`. Verify any generator or `CardData` change against `CardUrlStabilityTest`.
- **Schema.org & Sitemaps:** Every card page requires compliant JSON-LD via [`CardSchemaGenerator.java`](seo/CardSchemaGenerator.java) and sitemap indexing via [`SitemapGenerator.java`](seo/SitemapGenerator.java).

## 3. Companion Compression, Caching & Firestore
- **Upload Minification & Brotli Compression:** Production S3 uploads via [`WebAssetUploader.java`](deploy/WebAssetUploader.java) minify HTML/CSS ([`HTMLMinifier.java`](deploy/HTMLMinifier.java), [`CSSMinifier.java`](deploy/CSSMinifier.java)) and Brotli-compress in memory ([`BrotliCompressor.java`](deploy/BrotliCompressor.java), `Content-Encoding: br`). Local `output/` stays uncompressed and respects incremental timestamps in [`TimestampTracker.java`](core/TimestampTracker.java).
- **Firestore Resilience:** Batch writes via `WriteBatch` ($\le 500$ ops/batch). [`LocalDevPipeline.java`](pipeline/LocalDevPipeline.java) and [`FirestoreRatingInjector.java`](firebase/FirestoreRatingInjector.java) must degrade gracefully in offline/missing-credential environments.
- **Secret Hygiene:** Keep `firebase/`, `*adminsdk*.json`, `src/main/resources/config/firebase_config.json`, and `.env*` gitignored and mode `600`; source pipeline secrets from environment variables.
