---
name: enrich-market-data
description: Run market valuation scrapers (Point130, SportsCardsPro, TCDB, Beckett), update market-data-cache.json, and apply IQR outlier filtering. Trigger when updating sports card pricing or sales comps.
---

# Market Data Enrichment Skill

Use this skill to fetch, filter, and cache sports card market valuations and checklist data for `card-collectionJava`.

## 1. Execution Commands

### A. Point130 Completed Sales Comps
```bash
./mvnw test-compile exec:java@enrich-market-data
```

### B. SportsCardsPro Pricing & Tier Enrichment
```bash
./mvnw test-compile exec:java@enrich-sportscardspro
```

### C. TCDB Checklist Verification
```bash
./mvnw test-compile exec:java@enrich-tcdb
```

### D. Beckett Value Enrichment (`MrtorteBeckettEnricher`)
```bash
./mvnw test-compile exec:java@enrich-beckett
```

## 2. Invariants & Data Safeguards
1. **IQR Outlier Filtering:** Outliers are filtered using $1.5 \times \text{IQR}$ over trimmed transaction medians to prevent misattributed reprints or altered slabs from skewing valuations.
2. **Context Protection:** Never load `content/json/market-data-cache.json` (~197 KB) in full (enforced by `.agents/hooks.json`). Use `grep` via `run_command` or bounded `read_file` slices ($\le 100$ lines).
3. **Privacy Invariant:** Private acquisition costs from internal ledgers must never be exposed in public Schema.org output or AI manifests (`llms.txt`).
4. **Subagent Offloading:** Offload large batch scraping runs to an isolated background task or `invoke_subagent` returning a concise summary.
