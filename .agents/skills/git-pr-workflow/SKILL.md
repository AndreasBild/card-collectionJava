---
name: git-pr-workflow
description: Run the 6-stage git branching, quality gate verification, selective commit staging, and PR lifecycle. Trigger when committing code, opening a PR, or syncing main after merge.
---

# Git & PR Lifecycle Workflow Skill

Use this skill to execute branch isolation, quality verification, and Pull Request delivery in `card-collectionJava`.

## 1. The 6-Stage Lifecycle

1. **Analysis & Discovery:** Review requirements, inspect typed records (`CardData`, `CardJson`), and verify invariants.
2. **Architecture & Design:** Confirm CWV budgets, URL stability, and companion compression impact.
3. **Branch Isolation:** Never edit or commit on `main` (enforced by `.agents/hooks.json`). Create an isolated branch:
   ```bash
   git checkout -b <feat|fix|chore>/<short-description>
   ```
4. **TDD & Inner Loop:**
   - `./mvnw test-compile`
   - `./mvnw test -Dtest=TargetClassTest`
5. **Quality Gate (Outer Gate):**
   - `./mvnw spotless:check` (or `./mvnw spotless:apply`)
   - `./mvnw clean test` (or targeted regression suite if user has dirty `cards.json`)
   - `./mvnw exec:java@local` (when templates, generators, or assets changed)
6. **Commit, PR & Sync:**
   - Stage **only** files modified for the task (never `git add .` or `git add -A`; never stage unrelated dirty files or secrets).
   - Commit with a semantic message: `feat(...)`, `fix(...)`, `chore(...)`, `docs(...)`.
   - Push to `origin`:
     ```bash
     git push -u origin <branch-name>
     ```
   - Open a Pull Request (prefix-matchable command, no `$(...)`):
     ```bash
     gh pr create --base main --fill
     ```
   - If branch protection permits CLI merge, run `gh pr merge --squash --delete-branch`. If GitHub base branch policy prohibits CLI merge, **never** bypass with `--admin` — report the PR URL for Web UI merge.
   - Once merged, sync local `main` using separate prefix-matchable commands:
     ```bash
     git fetch origin main
     git checkout main
     git merge --ff-only origin/main
     git branch -d <branch-name>
     ```
