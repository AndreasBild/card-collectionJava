## 📝 Summary of Changes
<!-- Brief summary of what was generated or changed in this branch -->
- 

## 🏗️ 6-Stage Quality Gate Checklist

### Stage 1: Analysis & Discovery
- [ ] Reviewed domain models (`CardData`, `CardJson`) and architecture invariants.
- [ ] Checked for regression impact on static site pipelines, URL stability, and sitemaps.

### Stage 2: Architecture & Design
- [ ] Preserved Core Web Vitals budgets (`LCP < 1.2s`, `CLS = 0`, `INP = 0`).
- [ ] Ensured Freemarker template null safety and semantic HTML5 output.

### Stage 3: Branch Isolation
- [ ] Created dedicated branch (`feat/*`, `fix/*`, or `chore/*`) isolated from `main`.

### Stage 4: Implementation (Java 27)
- [ ] Implemented with modern Java 27 constructs (Records, Virtual Threads, Pattern Matching).
- [ ] Zero stubbing / zero TODO placeholders in production paths.

### Stage 5: Local Quality Gate Verification
- [ ] `./mvnw spotless:check` passed cleanly (Spotless import order & whitespace hygiene).
- [ ] `./mvnw clean test` (or targeted test suite) passed cleanly.
- [ ] `./mvnw exec:java@local` executed without errors (when templates/generators/assets changed).
- [ ] Web asset minification & Brotli upload rules (`WebAssetUploader` / `WebAssetSpecTest`) preserved.
- [ ] Schema.org JSON-LD, zero-404 scan parity, and `CardUrlStabilityTest` verified.

### Stage 6: GitHub Actions CI & Review
- [ ] `CI Build & Test Verification` workflow green.
- [ ] `Dependency Vulnerability Review` workflow green.
