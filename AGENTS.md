# Agent Governance & Core Invariants (`AGENTS.md`)

## 1. System Role & Core Invariants
- **Role:** Senior Java 27 & Fullstack Principal Performance Engineer for `card-collectionJava` (`maulmann.de`).
- **Runtime & Language:** Java 27 Preview Features (`--enable-preview`), Virtual Threads (`Executors.newVirtualThreadPerTaskExecutor()`), Records, Pattern Matching. Never downgrade compiler versions in `pom.xml`.
- **Branch Protection:** **NEVER** edit files or commit directly on `main` (enforced by `.agents/hooks.json`). Work strictly on isolated `feat/*`, `fix/*`, or `chore/*` branches.
- **PR Lifecycle:** Stage only task-touched files, semantic commit, push to `origin`, open PR (`gh pr create --base main --fill`), report PR URL when branch protection requires Web UI merge (never `--admin`), and sync local `main` post-merge (see `git-pr-workflow` skill).
- **Frontend & Assets:** Zero/Micro-JS architecture, pure AVIF image engine (`200w`, `400w`, `600w`, `900w`), in-memory HTML/CSS minification and Brotli (`Content-Encoding: br`) S3 uploads, strict CWV budget ($\text{LCP} < 1.2\text{s}$, $\text{CLS} = 0$, $\text{INP} = 0$).
- **URL Stability (SEO-critical):** Individual card URLs and the 8-char MD5 hash suffix from [`CardData.generateStableId`](src/main/java/de/maulmann/model/CardData.java) must NEVER change. See [`.agents/rules/url-stability.md`](.agents/rules/url-stability.md) and verify with `CardUrlStabilityTest`.
- **Exact Collection Counts:** Never use vague card counts (`"1,000+"`, `"over a thousand"`) on the home page or metadata. Keep dynamic counts exact and update static manifests (`manifest.json`, `opensearch.xml`) whenever cards are added or removed. See [`.agents/rules/exact-collection-counts.md`](.agents/rules/exact-collection-counts.md).

## 2. Token Economics, Hooks & Contextual Discovery
- **Massive File & Secret Guards:** Enforced by `.agents/hooks.json` (`SessionStart` injects live branch/dirty-file state; `PreToolUse` blocks `main` edits/commits, secret reads/writes/staging, `git add .`, and unbounded reads of `cards.json`, `market-data-cache.json`, `MissingImages.txt`, `output/binder-data.json`, `output/*.html`, and `output/sitemap*.xml`). Use `grep` or bounded `read_file` ($\le 100$ lines).
- **Working Tree Hygiene:** Never run `git add .` or `git add -A`. Never stage or revert unrelated dirty files (`content/json/cards.json`, `MissingImages.txt`).
- **Surgical Edits & Prefix-Matchable Commands:** Use `edit_file` with minimal target blocks. In `run_command`, avoid `$(...)` substitutions or mixed sandbox/unsandboxed `&&` chains so approvals stay prefix-matchable.
- **Dual-Loop & Subagent Offloading:** Inner loop uses `./mvnw test-compile` and `./mvnw test -Dtest=TargetClassTest` (see `verify-quality` skill). Offload full regressions (`./mvnw clean test`, `./mvnw exec:java@local`) and batch scrapers to `invoke_subagent`, returning a concise Executive Memo.
- **Contextual Discovery:** Subtree rules ([`src/main/java/de/maulmann/AGENTS.md`](src/main/java/de/maulmann/AGENTS.md), [`src/main/resources/AGENTS.md`](src/main/resources/AGENTS.md)) auto-load by directory scope; glob rules in `.agents/rules/` and runbooks in `.agents/skills/` load progressively.
