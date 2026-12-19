# 🏀 maulmann.de – Card Collection Engine (`card-collectionJava`)

[![Java 27](https://img.shields.io/badge/Java-27%20Preview-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Maven Build & CI](https://img.shields.io/badge/Build-Maven%203.9+-C71A36?logo=apachemaven&logoColor=white)](pom.xml)
[![Zero-JS Performance](https://img.shields.io/badge/Performance-Core%20Web%20Vitals%20100-brightgreen)](https://www.maulmann.de)
[![LLMO & SEO](https://img.shields.io/badge/SEO-Schema.org%20JSON--LD-blue)](src/main/java/de/maulmann/seo/CardSchemaGenerator.java)
[![Code Style: Spotless](https://img.shields.io/badge/Code%20Style-Spotless%20Google%20Java-blue)](pom.xml)

> **High-Performance Static Site Generator (SSG) & Publishing Pipeline** for [maulmann.de](https://www.maulmann.de) – the ultimate Juwan Howard Super Collector Archive and Showcase.

---

## 🚀 Key Features & Highlights

- **⚡ Zero / Micro-JS Architecture:** Blazing-fast static delivery with zero layout shifts ($\text{CLS} = 0$, $\text{LCP} < 1.2\text{s}$).
- **🖼️ Pure AVIF Next-Gen Image Engine:** Multi-threaded responsive AVIF generation (`.avif`, `200w`, `400w`, `600w`, `900w`) via Virtual Threads and `avifenc`, with automated orphan image sweeping and scan-existence checks (zero 404 image URLs).
- **🤖 LLM & Search Engine Optimization (LLMO/SEO):** Comprehensive **Schema.org JSON-LD** structured data (`VisualArtwork`, `Product`, `BreadcrumbList`, `FAQPage`, `CollectionPage`, `ItemList`) via [`CardSchemaGenerator`](src/main/java/de/maulmann/seo/CardSchemaGenerator.java), canonical URLs, Open Graph, Twitter Cards, `llms.txt`, and Google Image XML sitemaps.
- **🗜️ Pre-Compressed Asset Pipeline:** Automated in-place minification and synchronous companion compression (**GZIP** `.gz` and **Brotli** `.br`).
- **🔄 Incremental & Cache-Aware Builds:** Deterministic timestamp caching (`generation-timestamps.properties`) preventing redundant rendering.
- **📖 3D 9-Pocket Collector's Binder:** Realistic 3D flip-page binder view ([`BinderPageGenerator`](src/main/java/de/maulmann/pages/BinderPageGenerator.java)) with keyboard navigation and page jump shortcuts.
- **🌈 Parallel Rainbow Tracker:** Strict single-card parallel completion matrix ([`RainbowPageGenerator`](src/main/java/de/maulmann/pages/RainbowPageGenerator.java)) with visual progress indicators and rare 1/1 badges.
- **🔍 Side-by-Side Spec Comparison Matrix:** Compare multiple cards with front/back scan synchronization, difference-highlighting, and direct URL sharing (`#compare=...`).
- **📱 PWA Offline & Security Hardened:** Offline AVIF image caching (LRU 250), Service Worker navigation preload, app shortcuts, strict Content Security Policy (CSP), and permissions policies.
- **☁️ Cloud & Discovery Integration:**
  - **AWS S3 & CloudFront:** Static asset hosting and automatic CDN cache invalidation.
  - **Google Firebase Firestore:** Real-time community rating injection and seeding.
  - **IndexNow API:** Instant indexing submissions to search engines on publish.

---

## 📁 Repository Quick Links & Documentation

- 📘 [**ARCHITECTURE.md**](ARCHITECTURE.md) – Detailed system architecture, data DAG, and the 6-stage development lifecycle.
- 🤖 [**AGENTS.md**](AGENTS.md) – Operational guidelines, Java 27 invariants, and Antigravity governance.
- 📜 [**llms.txt**](llms.txt) – AI crawler manifest and semantic structure map.

---

## 🛠️ Quickstart & Execution Commands

### Prerequisites
- **JDK 27** (with preview features enabled)
- **Maven 3.9+** (or use the bundled `./mvnw` wrapper)

### 1. Local Development Build (Fast, Offline)
Runs incremental site generation without external network calls (skips AWS, Firebase remote seeding, IndexNow):
```bash
./mvnw exec:java@local
```
To build and start the embedded loopback preview web server:
```bash
./mvnw exec:java@local -Dexec.args="--serve"
```

### 2. Full Production Pipeline Build
Executes full site generation, image optimization, minification, compression, Firestore sync, sitemaps, and deployment triggers:
```bash
./mvnw exec:java@prod
```

### 3. Code Quality & Test Suite
```bash
# Run all JUnit 5 unit & integration tests
./mvnw test

# Verify and apply Spotless code formatting
./mvnw spotless:check
./mvnw spotless:apply
```

---

## 🏗️ Project Architecture Map

```text
content/json/                      # Source datasets (cards.json, market-data-cache.json, etc.)
src/main/
├── java/de/maulmann/
│   ├── core/                      # Shared utilities, templates, file & timestamp tracking
│   ├── deploy/                    # Minifiers, GZIP/Brotli compressors, S3/CloudFront uploaders
│   ├── firebase/                  # Firebase config, Firestore rating injector & seeder
│   ├── market/                    # Pricing loaders, Point130/PSA/TCDB/SportsCardsPro/Beckett enrichers
│   ├── media/                     # AVIF ImageConverter, CardImageResolver, missing-scan reports, SVG sparklines
│   ├── model/                     # Immutable records (CardData, CardJson, CardIndex, PopReport, PricePoint, stats)
│   ├── pages/                     # Card, Binder, Rainbow, Static, RelatedCard & File generators
│   ├── pipeline/                  # SiteBuilderPipeline, LocalDevPipeline & HtmlToJsonConverter
│   └── seo/                       # JSON-LD schemas, metadata renderer, sitemaps, llms.txt & IndexNow
└── resources/
    ├── css/                       # Vanilla CSS styles & theme tokens
    ├── pwa/                       # Service Worker, manifest & collector JS
    └── templates/                 # Freemarker UI templates (.ftlh)
output/                            # Generated static site distribution
```

---

## 📄 License & Ownership
Private collection archive and publishing pipeline © Andreas Bild ([maulmann.de](https://www.maulmann.de)).
