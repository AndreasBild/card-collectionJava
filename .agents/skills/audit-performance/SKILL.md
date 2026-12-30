---
name: audit-performance
description: Audit Core Web Vitals, HTML/CSS minification payloads, Brotli upload compression rules, zero-404 image parity, and asset budgets for maulmann.de.
---

# Performance & Compression Audit Skill

Use this skill to inspect and optimize Core Web Vitals (LCP < 1.2s, CLS = 0, INP = 0) and asset delivery sizes for `card-collectionJava`.

## Verification & Audit Steps

### 1. Execute Local Build
```bash
./mvnw compile exec:java@local
```

### 2. Verify Payloads, Brotli Upload Rules & Zero-404 Scan Integrity
```bash
ls -lh output/*.html
./mvnw test -Dtest=HtmlLinkAndAssetValidatorTest,WebAssetSpecTest,WebAssetUploaderTest
```
Confirms local HTML payload sizes, zero missing `<img>`/`<source srcset>`/JSON scan URLs across `rainbows.html`, `binder.html`, and `binder-data.json`, and in-memory Brotli (`Content-Encoding: br`) upload rules (no `.br`/`.gz` companions are written to local `output/`).

### 3. Local Preview Audit
```bash
./mvnw compile exec:java@local -Dexec.args="--serve"
```
Open `http://localhost:8081` (override via `--port=<port>`) in Chrome DevTools to verify:
- **Network:** Pure `image/avif` delivery and payload sizes (Brotli `Content-Encoding: br` is verified in production/CDN or via `WebAssetUploaderTest`).
- **Performance:** $\text{LCP} < 1.2\text{s}$, $\text{INP} = 0\text{ms}$.
- **Layout:** $\text{CLS} = 0$ (explicit `width`/`height` on all `<img>` elements).
