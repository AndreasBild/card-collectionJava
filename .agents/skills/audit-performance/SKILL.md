---
name: audit-performance
description: Audit Core Web Vitals, HTML/CSS minification payloads, Brotli/Gzip compression ratios, zero-404 image parity, and asset budgets for maulmann.de.
---

# Performance & Compression Audit Skill

Use this skill to inspect and optimize Core Web Vitals (LCP < 1.2s, CLS = 0, INP = 0) and asset delivery sizes for `card-collectionJava`.

## Verification & Audit Steps

### 1. Execute Local Build
```bash
./mvnw exec:java@local
```

### 2. Verify Pre-Compression Companions & Zero-404 Scan Integrity
```bash
ls -lh output/*.html output/*.br output/*.gz
./mvnw test -Dtest=HtmlLinkAndAssetValidatorTest
```
Confirms every generated HTML/CSS file has `.gz` and `.br` companions and zero missing `<img>`/`<source srcset>`/JSON scan URLs across `rainbows.html`, `binder.html`, and `binder-data.json`.

### 3. Local Preview Audit
```bash
./mvnw exec:java@local -Dexec.args="--serve"
```
Open `http://localhost:8080` in Chrome DevTools to verify:
- **Network:** Brotli/AVIF payload sizes and `image/avif` pure AVIF delivery.
- **Performance:** $\text{LCP} < 1.2\text{s}$, $\text{INP} = 0\text{ms}$.
- **Layout:** $\text{CLS} = 0$ (explicit `width`/`height` on all `<img>` elements).
