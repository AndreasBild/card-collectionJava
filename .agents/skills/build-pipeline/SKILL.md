---
name: build-pipeline
description: Execute local development or full production pipeline for card-collectionJava, verify outputs, and diagnose build issues.
---

# Build Pipeline Skill

Use this skill to execute and verify the static site generation pipeline for `card-collectionJava`.

## Pipeline Execution Modes

### 1. Local Development Build (Fast, Offline)
Runs incremental site generation without external network calls to AWS, Firestore remote seeding, or IndexNow:
```bash
./mvnw exec:java@local
```
With embedded loopback preview server:
```bash
./mvnw exec:java@local -Dexec.args="--serve"
```

### 2. Full Production Build
Runs full generation including image optimization, minification, compression, Firestore injection, and sitemaps:
```bash
./mvnw exec:java@prod
```

### 3. Generate Card Files Only
```bash
./mvnw exec:java@generate-files
```

## Verification Checklist
1. Confirm generated `.html` files exist under `output/`.
2. Confirm companion `.html.gz` and `.html.br` files exist alongside generated HTML.
3. Confirm `output/generation-timestamps.properties` is updated.
4. Run `./mvnw test -Dtest=HtmlLinkAndAssetValidatorTest` to verify zero broken links or missing scan URLs.
5. On errors, check logs for Freemarker `TemplateException`, missing image paths, or JSON parsing issues.
