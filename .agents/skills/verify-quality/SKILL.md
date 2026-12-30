---
name: verify-quality
description: Run Spotless formatting (imports & whitespace), Java 27 compiler analysis, JUnit 6 unit/integration tests, golden master snapshots, URL stability checks, and HTML/asset link validation. Trigger when verifying changes, fixing formatting, or running pre-PR quality gates.
---

# Quality Verification, Formatting & Snapshot Skill

Use this skill to enforce Spotless formatting (imports & whitespace), Java 27 preview compilation (`-Xlint:all`), JUnit 6 test coverage, URL stability, and generated HTML/asset integrity in `card-collectionJava`.

## 1. Inner Loop (Fast Feedback)
```bash
./mvnw test-compile
./mvnw test -Dtest=TargetClassTest
./mvnw spotless:check
```

## 2. Outer Quality Gate (Pre-PR)
```bash
./mvnw spotless:apply
./mvnw clean test
```
- Offload full regression runs (`./mvnw clean test`) to `invoke_subagent` so only a concise pass/fail Executive Memo enters main context.
- Resolve unchecked casts, deprecation warnings, or Spotless violations before committing.

## 3. Snapshots, URL Stability & Asset Integrity
```bash
./mvnw test -Dtest=HtmlSnapshotTest,HtmlLinkAndAssetValidatorTest,CardUrlStabilityTest
```
- **`HtmlSnapshotTest`:** If Freemarker templates changed intentionally, inspect the diff and update the golden master expectation.
- **`HtmlLinkAndAssetValidatorTest`:** Confirms generated `<a href>`, `<link href>`, `<script src>`, `<img src>`, `<source srcset>`, and `binder-data.json` scan URLs exist with zero 404s.
- **`CardUrlStabilityTest`:** Pins `CardData.generateStableId` and every published URL in `src/test/resources/golden/card-urls.txt`. After *adding* new cards, refresh with `./mvnw test -Dtest=CardUrlStabilityTest -Dgolden.update=true` and confirm additions only. Note: pre-existing unstaged edits in `content/json/cards.json` will cause local failures if they alter hash-relevant fields.
- **Surefire Preview Flags:** Ensure surefire includes `--enable-preview --enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow`.
