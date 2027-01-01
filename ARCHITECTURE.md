# Architecture & Agent Workflow Guide (`card-collectionJava`)

## 1. System Overview & Core Objectives
`card-collectionJava` is an ultra-high-performance static site generation (SSG) pipeline and publishing engine for **maulmann.de** (the Juwan Howard Super Collector archive & showcase).

### Core Architectural Principles:
- **Zero-JS / Micro-JS Delivery:** Maximum performance, near-perfect Core Web Vitals (`LCP < 1.2s`, `INP = 0`, `CLS = 0`).
- **LLM & Search Engine Optimization (LLMO/SEO):** Schema.org JSON-LD structured entity data (`ItemPage` with `ImageObject`, `VisualArtwork`, `BreadcrumbList`, `FAQPage`, `CollectionPage`, `ItemList`, plus `Product` when rated) injected on card and hub pages via `CardSchemaGenerator`.
- **Pre-computed Asset Pipeline:** Pure AVIF conversion (`200w`, `400w`, `600w`, `900w`), plus in-memory HTML/CSS minification and Brotli (`Content-Encoding: br`) compression on S3 upload via `WebAssetUploader`.
- **Incremental & Cache-Aware Builds:** Deterministic file modification tracking to eliminate redundant generation cycles.
- **Automated Cloud Sync & Discovery:** Seamless integration with AWS S3/CloudFront, Google Firebase Firestore, and IndexNow.
- **Upstream Data Ingestion:** Card datasets are maintained in the upstream `cardCollection` project (MySQL / Spring Boot) and exported directly into `content/json/` (`cards.json`, `wantlist.json`, `baseball.json`, `flawless.json`, `panini.json`) before triggering pipeline builds.
- **Permanent 301 Redirects (SEO):** Retired card URLs are mapped in `content/json/url-redirects.json` and emitted by `UrlRedirects` as static HTML stubs plus S3 `websiteRedirectLocation` headers.

---

## 2. Agent Infrastructure & Development Lifecycle

The development infrastructure combines **Local Generation (Antigravity)**, **IDE Verification & Commit (IntelliJ IDEA)**, and **Automated CI Verification (GitHub Actions)**.

```mermaid
flowchart TD
    subgraph Step1 ["1. Initialization (Branch Isolation)"]
        Main["Branch: main"] -->|Create Feature Branch| FB["Branch: feat/*, fix/*, chore/*"]
    end

    subgraph Step2 ["2. Generation (Antigravity)"]
        FB -->|Orchestrator & Skills| AG["Antigravity Agent (Local Workspace)"]
        AG -->|Generate / Refactor Code| Files["Local File Changes"]
    end

    subgraph Step3_4 ["3 & 4. Compile, Analyze & Verify"]
        Files --> Sync["IntelliJ IDEA / Maven Wrapper"]
        Sync --> Compile["Java 27 Preview Compile & -Xlint:all"]
        Sync --> Tests["Spotless + JUnit 6 + URL Stability Tests"]
        Sync --> Assets["Local Pipeline Dry-Run & Zero-404 Check"]
    end

    subgraph Step5 ["5. Selective Commit & Push"]
        Compile & Tests & Assets --> Commit["Selective Stage, Semantic Commit & Push"]
    end

    subgraph Step6 ["6. PR & GitHub Actions CI"]
        Commit --> PR["Open Pull Request to main"]
        PR --> CI["CI Build, Spotless, Tests & Dependency Review"]
        CI -->|Pass & Review| Merge["Merge into main"]
    end
```

---

## 3. Strict Workflow Governance Rules

To prevent faulty generated code from reaching production, **Antigravity and all developers must strictly obey these workflow rules**:

### 3.1 Feature-Branching & Main Protection
- **No Direct Changes on Main:** Direct file edits and commits on `main` are forbidden (deterministically enforced by `.agents/hooks.json`). All work is isolated in dedicated branches (`feat/*`, `fix/*`, `chore/*`).
- **Branch Isolation:** Each discrete task uses its own branch created off `main` before edits begin.

### 3.2 Six-Stage Workflow Cycle
1. **Initialization:** Create a dedicated branch (`feat/*`, `fix/*`, `chore/*`) off `main`.
2. **Generation:** Use Antigravity (Orchestrator, scoped rules, and skills) to implement changes.
3. **Compile & Type Check:** Verify Java 27 preview compilation (`./mvnw test-compile`) and Spotless formatting (`./mvnw spotless:check`).
4. **Refining & Verification:** Run targeted JUnit 6 tests, URL stability guards (`CardUrlStabilityTest`), and snapshot/link checks (`HtmlSnapshotTest`, `HtmlLinkAndAssetValidatorTest`).
5. **Selective Commit & Push:** Stage only task-touched files (never `git add .` or secrets), commit semantically, and push to `origin`.
6. **PR & GitHub Actions CI:** Open a Pull Request against `main`. GitHub Actions executes `CI Build & Test Verification` and `Dependency Vulnerability Review` before merge into `main`.

---

## 4. High-Level Technical Pipeline Flow

```mermaid
flowchart TD
    subgraph Inputs ["1. Raw Inputs & Assets"]
        HTML["Raw Content / JSON (content/)"]
        IMG["Original Images (images/)"]
        FTL["Freemarker Templates (templates/)"]
        FS[("Firebase Firestore (Card Ratings)")]
    end

    subgraph CoreEngine ["2. Processing Engine (Java 27)"]
        Loader["CardDataLoader"]
        Tracker["TimestampTracker & FileTracker"]
        Gen["CardPageGenerator & SharedTemplates"]
        Binder["BinderPageGenerator & RainbowPageGenerator"]
        Static["StaticPageGenerator"]
        Schema["CardSchemaGenerator (JSON-LD)"]
        ImgConv["ImageConverter (Pure AVIF/Responsive)"]
        Rating["FirestoreRatingInjector"]
    end

    subgraph Optimization ["3. Discovery & Upload Compression"]
        Sitemap["SitemapGenerator"]
        Uploader["WebAssetUploader (In-Memory)"]
        Min["HTMLMinifier, CSSMinifier & JSMinifier"]
        CompBR["BrotliCompressor (br)"]
    end

    subgraph Outputs ["4. Output & Deployment"]
        Dist["Static Site Output (output/)"]
        AWS["AWS S3 + CloudFront CDN"]
        INow["IndexNow API Submissions"]
    end

    HTML --> Loader
    IMG --> ImgConv
    Loader --> Gen & Binder & Static
    FTL --> Gen & Binder & Static
    FS <--> Rating
    Rating --> Gen
    Gen & Binder & Static --> Schema --> Dist
    ImgConv --> Dist
    Gen & Binder & Static --> Sitemap --> Dist
    Tracker -.-> Loader
    Dist --> Uploader
    Uploader --> Min --> CompBR --> AWS
    Sitemap --> INow
```

---

## 5. Directory Layout & Module Responsibilities

```text
.
├── .agents/
│   ├── hooks.json                    # SessionStart + PreToolUse deterministic guards
│   ├── rules/
│   │   ├── exact-collection-counts.md # Glob-triggered exact card count rule
│   │   └── url-stability.md          # Glob-triggered SEO URL stability invariant
│   ├── scripts/
│   │   ├── session-start.sh          # Injects live git branch & dirty-file summary
│   │   └── pre-tool-guard.sh         # Blocks main edits/commits, secrets, git add ., huge reads
│   └── skills/                       # Progressive on-demand skills (audit-performance, build-pipeline,
│                                     # enrich-market-data, git-pr-workflow, optimize-context,
│                                     # verify-quality, verify-schema)
├── .editorconfig                     # Standardized formatting for IntelliJ IDEA & Antigravity
├── .geminiignore                     # AI context exclusions aligned with .gitignore
├── .github/
│   ├── dependabot.yml                # Weekly Maven & GitHub Actions dependency updates
│   ├── pull_request_template.md      # 6-stage quality gate PR checklist
│   └── workflows/
│       ├── ci.yml                    # Spotless, JUnit 6 & Dependency Vulnerability Review
│       └── market-enrichment.yml     # Weekly scheduled market data refresh
├── AGENTS.md                         # Lean root governance kernel (<= 35 lines)
├── ARCHITECTURE.md                   # System topology, workflow rules, and invariants
├── README.md                         # Project overview & quickstart
├── llms.txt                          # Static AI crawler manifest ref (live llms*.txt generated in output/)
├── output/                           # Generated site artifacts (.html, .avif, sitemaps, llms*.txt, rss.xml)
│   └── generation-timestamps.properties # Build-cache tracking file
├── content/json/                     # JSON datasets (cards.json, url-redirects.json, market-data-cache.json, etc.)
├── images/                           # Source image assets
└── src/
    ├── main/
    │   ├── java/de/maulmann/
    │   │   ├── AGENTS.md             # Backend & pipeline invariants (subtree-scoped)
    │   │   ├── core/                 # CardUtils, FileTracker, HashUtils, SharedTemplates,
    │   │   │                         # SimpleLazyConstant, TimestampTracker, UrlRedirects
    │   │   ├── deploy/               # BrotliCompressor, CSSMinifier, HTMLMinifier, JSMinifier,
    │   │   │                         # DeploymentMetrics, S3Uploader, WebAssetUploader
    │   │   ├── firebase/             # FirebaseConfigManager, FirestoreRatingInjector, FirestoreRatingSeeder
    │   │   ├── market/               # CardDataLoader, CardMarketEnricher, CardPricingService, MarketDataCache,
    │   │   │                         # MarketPriceFetcher, Point130Client, PsaCertScraper, SportsCardsProParser,
    │   │   │                         # TcdbParser, MrtorteBeckettEnricher, BeckettValueCache, ValuationOverridesLoader
    │   │   ├── media/                # CardImageResolver, ImageConverter, MissingImagesReport, SvgSparklineGenerator
    │   │   ├── model/                # CardData, CardJson, CardIndex, CardStatsService, MarketDataEntry,
    │   │   │                         # BeckettValueEntry, PopReport, PricePoint, ValuationOverride
    │   │   ├── pages/                # BinderPageGenerator, CardPageGenerator, CardPageModel, FileGenerator,
    │   │   │                         # RainbowPageGenerator, RelatedCardFinder, StaticPageGenerator
    │   │   ├── pipeline/             # SiteBuilderPipeline, LocalDevPipeline
    │   │   └── seo/                  # CardMetadataRenderer, CardSchemaGenerator, CardSchemaNodes, HtmlSpecs,
    │   │                             # IndexNowService, JsonLd, RainbowSchema, RatingCache, SiteDiscoveryFiles,
    │   │                             # SitemapCollector, SitemapGenerator, SitemapImageResolver, SitemapXmlWriter,
    │   │                             # TriviaManager
    │   └── resources/
    │       ├── AGENTS.md             # Frontend, Freemarker & PWA invariants (subtree-scoped)
    │       ├── css/                  # CSS styling & visual tokens
    │       ├── pwa/                  # PWA serviceWorker, manifest & collector features
    │       └── templates/            # Freemarker (.ftlh) UI templates
    └── test/
        └── java/de/maulmann/         # JUnit 6 unit, snapshot, stability & integration tests
```

---

## 6. Execution Commands & Verification

### 6.1 Local Development Build
Runs an incremental build without invoking external APIs (skips AWS, upload compression, CloudFront, and IndexNow):
```bash
./mvnw compile exec:java@local
# Or with embedded loopback preview web server (defaults to http://localhost:8081):
./mvnw compile exec:java@local -Dexec.args="--serve"
```

### 6.2 Full Production Pipeline Build
Executes the full pipeline (image conversion, in-memory minification & Brotli upload compression, Firestore sync, sitemaps, deployment triggers):
```bash
./mvnw compile exec:java@prod
# Or:
./mvnw clean compile exec:java -Dexec.mainClass="de.maulmann.pipeline.SiteBuilderPipeline"
```

### 6.3 Code Quality & Test Suite Execution (Local & CI)
```bash
# Run all unit and integration tests
./mvnw test

# Fast single test class execution (inner loop)
./mvnw test -Dtest=TargetClassTest

# Check and apply Spotless code formatting
./mvnw spotless:check
./mvnw spotless:apply
```

### 6.4 Market Data & Checklist Enrichment Profiles
Execute specialized ingestion and pricing enrichers without full site generation:
```bash
# Enrich sales comps & cert census from Point130 / PSA
./mvnw test-compile exec:java@enrich-market-data

# Enrich condition pricing from SportsCardsPro
./mvnw test-compile exec:java@enrich-sportscardspro

# Enrich card checklist and attributes from TCDB
./mvnw test-compile exec:java@enrich-tcdb

# Enrich Beckett values
./mvnw test-compile exec:java@enrich-beckett
```

---

## 7. Critical Invariants

When proposing changes, creating PRs, or refactoring code:

1. **Upload Minification & Brotli Compression Sync:**
   - Production S3 uploads go through [WebAssetUploader](src/main/java/de/maulmann/deploy/WebAssetUploader.java), which applies [HTMLMinifier](src/main/java/de/maulmann/deploy/HTMLMinifier.java), [CSSMinifier](src/main/java/de/maulmann/deploy/CSSMinifier.java), [JSMinifier](src/main/java/de/maulmann/deploy/JSMinifier.java), and in-memory [BrotliCompressor](src/main/java/de/maulmann/deploy/BrotliCompressor.java) (`Content-Encoding: br`) with explicit cache headers. Local `output/` artifacts remain uncompressed.
2. **Incremental Cache Integrity:**
   - Never arbitrarily wipe `output/generation-timestamps.properties`. Respect [TimestampTracker](src/main/java/de/maulmann/core/TimestampTracker.java) logic to prevent unnecessary full regenerations.
3. **Structured Data Completeness (LLMO):**
   - Every generated card page must maintain a valid, complete JSON-LD Schema.org block generated by [CardSchemaGenerator](src/main/java/de/maulmann/seo/CardSchemaGenerator.java).
4. **Pure AVIF Standard & Zero-404 Scans:**
   - All images and responsive renditions must adhere to pure AVIF format (`200w`, `400w`, `600w`, `900w`), and missing scans must render placeholders instead of broken `<img>` or JSON URLs.
5. **URL Stability (SEO-Critical):**
   - Never alter `CardData.generateStableId` or existing published card HTML/AVIF URLs (guarded by `CardUrlStabilityTest`).
6. **Zero Heavy Client-Side Frameworks:**
   - Keep client-side footprint zero-JS or minimal vanilla JS. Do not introduce heavy frontend frameworks into the static templates.
7. **Secrets & External Credentials:**
   - AWS credentials and Firebase Service Account keys (`firebase/`, `*adminsdk*.json`, `firebase_config.json`, `.env*`) must never be committed to git and must remain mode `600`. Use environment variables and [FirebaseConfigManager](src/main/java/de/maulmann/firebase/FirebaseConfigManager.java).
