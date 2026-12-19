---
name: optimize-context
description: Audit agent context budgets, eliminate rule bloat, run recursive self-improvement (/learn), and align setup with Antigravity Orchestrator, hooks, and cross-repo skill sharing. Trigger when auditing token usage or optimizing agent setup.
---

# Context Optimization & Recursive Self-Improvement Skill

Use this skill to keep token usage minimal, eliminate unused configs, ingest learned patterns (`/learn`), and keep project setup aligned with current Antigravity capabilities.

## 1. Context Budget & Hygiene Audit
1. **Root `AGENTS.md` Budget:** Keep `AGENTS.md` strictly **<= 35 lines** (~400 tokens) with universal invariants only — zero duplicated skill tables or runbooks.
2. **Scoped Rules (`src/main/.../AGENTS.md` & `.agents/rules/*.md`):**
   - Put directory-specific invariants in subtree `AGENTS.md` files (auto-loaded by path).
   - Every file in `.agents/rules/` must carry YAML frontmatter (`trigger: glob` or `trigger: model_decision`) so it loads only when relevant.
3. **Progressive Skills (`.agents/skills/*/SKILL.md`):**
   - Every skill requires concise YAML frontmatter (`name`, `description` <= 50 tokens).
   - Keep runbooks modular and non-overlapping; move bulky references into `references/` or `scripts/`.
4. **Deterministic Enforcement (`.agents/hooks.json`):**
   - `SessionStart`: Inject live git branch and dirty-file summary once per session.
   - `PreToolUse`: Deterministically block `main` edits/commits, secret reads/writes/staging, `git add .`, and unbounded massive-file reads (`cards.json`, `market-data-cache.json`, `MissingImages.txt`, `output/*.html`, `output/binder-data.json`, `output/sitemap*.xml`).
5. **Dataset & Secret Isolation:** Keep `.geminiignore` aligned with `.gitignore` and never inline large JSON/HTML datasets in rules or docs.

## 2. Recursive Self-Improvement Loop (`/learn`)
Trigger on user corrections, repeated command friction, or scheduled weekly audits (`schedule` cron `0 9 * * 1`):
1. **Observe & Diagnose:** Identify the exact delta that would have prevented wasted tokens or failure.
2. **Guardrail Check:** Route 1-line absolute invariants to `AGENTS.md`, domain triggers to `.agents/rules/`, procedures to `.agents/skills/`, and hard blocks to `.agents/hooks.json`.
3. **Surgical Adaptation:** Apply minimal `edit_file` diffs and remove superseded rules at the same time. Never weaken branch protection, secret guards, Java 27 `--enable-preview`, or URL stability.
4. **Verify & PR:** Validate hook JSON/scripts, run `./mvnw spotless:check` if code changed, and open a PR on an isolated `chore/*` branch.

## 3. Current Antigravity Execution Patterns
- **Orchestrator (Plan / Execute Split):** Use **Orchestrator** (Gemini 4 Neon / Carbon planner paired with Gemini 4 Hydrogen executor) for multi-step features and refactors to minimize cost while keeping architectural rigor.
- **Subagent Offloading (`invoke_subagent`):** Offload full Maven builds (`./mvnw clean test`, `./mvnw exec:java@local`) and batch scrapers so only a concise **Executive Memo** enters main context.
- **Parallel Workflows (`run_workflow`):** Use Python workflow scripts for fanning out independent audits across many files or modules.
- **Cross-Project Reuse (`.agents/skills.json`):** Share common Java/git/context skills across sibling repos (e.g., `cardCollection`) via `.agents/skills.json` `inherits` or a local plugin instead of copying bootstrap scripts.
