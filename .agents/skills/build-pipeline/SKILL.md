---
name: build-pipeline
description: Execute local development or full production pipeline for card-collectionJava, verify outputs, and diagnose build issues.
---

# Build Pipeline Skill

Use this skill to execute and verify the static site generation pipeline for `card-collectionJava`.

## Pipeline Execution Modes

### 1. Local Development Build (Fast, Offline)
Runs incremental site generation without external network calls (skips AWS S3/CloudFront uploads, Brotli upload compression, and IndexNow calls):
```bash
./mvnw compile exec:java@local
```
With embedded loopback preview server (defaults to `http://localhost:8081`, override via `--port=<port>`):
```bash
./mvnw compile exec:java@local -Dexec.args="--serve"
```

### 2. Full Production Build
Runs full generation including image optimization, in-memory minification & Brotli upload compression, Firestore injection, and sitemaps:
```bash
./mvnw compile exec:java@prod
```

### 3. Generate Card Files Only
```bash
./mvnw compile exec:java@generate-files
```

## Verification Checklist
1. Confirm generated `.html` files exist under `output/`.
2. Confirm `output/sitemap*.xml`, `output/llms.txt`, `output/llms-full.txt`, and static 301 redirect stubs (`UrlRedirects`) exist under `output/` (Brotli `Content-Encoding: br` compression occurs in memory during `@prod` S3 upload).
3. Confirm `output/generation-timestamps.properties` is updated.
4. Run `./mvnw test -Dtest=HtmlLinkAndAssetValidatorTest` to verify zero broken links or missing scan URLs.
5. On errors, check logs for Freemarker `TemplateException`, missing image paths, or JSON parsing issues.
