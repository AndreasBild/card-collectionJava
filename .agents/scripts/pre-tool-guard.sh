#!/usr/bin/env python3
"""
Antigravity PreToolUse Lifecycle Guard for card-collectionJava.
Enforces:
1. Secret protection (blocks read/edit/write and git add on credential/secret files).
2. Bounded reads on massive dataset/generated files (cards.json, market-data-cache.json,
   MissingImages.txt, output/binder-data.json, output/*.html, output/sitemap*.xml).
3. Branch protection (blocks edit_file, write_file inside repo, and git commit on `main`).
4. Working tree hygiene (blocks `git add .`, `git add -A`, `git add --all`).
"""
import json
import os
import re
import subprocess
import sys

SECRET_PATTERNS = (
    re.compile(r"(?:^|(?<!de/maulmann)/)firebase/", re.IGNORECASE),
    re.compile(r"adminsdk.*\.json$", re.IGNORECASE),
    re.compile(r"firebase_config\.json$", re.IGNORECASE),
    re.compile(r"(?:^|/)\.env(?:\.|$)", re.IGNORECASE),
    re.compile(r"\.(?:pem|p12)$", re.IGNORECASE),
)

MASSIVE_SUFFIXES = (
    "content/json/cards.json",
    "content/json/market-data-cache.json",
    "MissingImages.txt",
    "output/binder-data.json",
)

MASSIVE_REGEXES = (
    re.compile(r"(?:^|/)output/[^/]+\.html$"),
    re.compile(r"(?:^|/)output/sitemap[^/]*\.xml$"),
)

GIT_ADD_SECRET_REGEX = re.compile(
    r"(?:^|[;&|]\s*)git\s+add\b[^;&|]*(?:(?<!de/maulmann/)firebase/|adminsdk|firebase_config\.json|(?:^|\s|[\"'])\.env(?:\.|\s|[\"']|$))",
    re.IGNORECASE,
)


def allow() -> None:
    print(json.dumps({"decision": "allow"}))
    sys.exit(0)


def deny(reason: str) -> None:
    print(json.dumps({"decision": "deny", "reason": reason}))
    sys.exit(0)


def get_branch(cwd: str) -> str:
    for cmd in (
        ["git", "symbolic-ref", "--short", "HEAD"],
        ["git", "rev-parse", "--abbrev-ref", "HEAD"],
    ):
        try:
            out = subprocess.check_output(
                cmd,
                cwd=cwd,
                stderr=subprocess.DEVNULL,
                text=True,
                timeout=2,
            ).strip()
            if out:
                return out
        except Exception:
            continue
    return ""


def normalize_path(path: str) -> str:
    return path.replace("\\", "/")


def is_secret_path(path: str) -> bool:
    norm = normalize_path(path)
    return any(p.search(norm) for p in SECRET_PATTERNS)


def is_massive_path(path: str) -> bool:
    norm = normalize_path(path)
    if any(norm.endswith(suffix) for suffix in MASSIVE_SUFFIXES):
        return True
    return any(p.search(norm) for p in MASSIVE_REGEXES)


def is_in_repo(path: str, cwd: str) -> bool:
    if not path:
        return False
    try:
        repo_root = os.path.realpath(cwd)
        target = path if os.path.isabs(path) else os.path.join(repo_root, path)
        real_target = os.path.realpath(target)
        return real_target == repo_root or real_target.startswith(repo_root + os.sep)
    except Exception:
        return False


def main() -> None:
    try:
        payload = json.load(sys.stdin)
    except Exception:
        allow()

    tool_call = payload.get("toolCall") or {}
    tool_name = tool_call.get("name", "")
    args = tool_call.get("args") or {}
    cwd = payload.get("cwd") or os.getcwd()

    if tool_name == "read_file":
        path = str(args.get("Path", ""))
        if is_secret_path(path):
            deny(
                "Secret Protection Invariant: Never read credential/secret files into agent context."
            )
        if is_massive_path(path):
            start = args.get("StartLine")
            end = args.get("EndLine")
            if start is None or end is None:
                deny(
                    "Massive File Invariant: Do not read cards.json, market-data-cache.json, "
                    "MissingImages.txt, output/binder-data.json, output/*.html, or "
                    "output/sitemap*.xml in full. Specify StartLine and EndLine (<= 150 lines) "
                    "or use grep via run_command."
                )
            try:
                if int(end) - int(start) > 150:
                    deny(
                        "Massive File Invariant: Line slice exceeds 150 lines. "
                        "Request a narrower StartLine/EndLine range (<= 100 lines recommended)."
                    )
            except (TypeError, ValueError):
                pass

    elif tool_name in ("edit_file", "write_file"):
        path = str(args.get("Path", ""))
        if is_secret_path(path):
            deny(
                "Secret Protection Invariant: Never modify credential/secret files via agent tools."
            )
        if is_in_repo(path, cwd) and get_branch(cwd) == "main":
            deny(
                "Branch Protection Invariant: Direct file edits on `main` are forbidden. "
                "Checkout an isolated feat/*, fix/*, or chore/* branch first."
            )

    elif tool_name == "run_command":
        cmd = str(args.get("CommandLine", ""))
        if re.search(r"(?:^|[;&|]\s*)git\s+add\s+(?:\.|-A|--all)(?:\s|$|[;&|])", cmd):
            deny(
                "Working Tree Hygiene Invariant: Never run `git add .` or `git add -A`. "
                "Stage only task-specific files to protect dirty datasets (cards.json, MissingImages.txt)."
            )
        if GIT_ADD_SECRET_REGEX.search(cmd):
            deny(
                "Secret Protection Invariant: Never stage credential/secret files (`firebase/`, "
                "`*adminsdk*.json`, `firebase_config.json`, `.env*`) into git."
            )
        if re.search(r"(?:^|[;&|]\s*)git\s+commit\b", cmd):
            if get_branch(cwd) == "main":
                deny(
                    "Branch Protection Invariant: Direct commits on `main` are forbidden. "
                    "Checkout an isolated feat/*, fix/*, or chore/* branch first."
                )

    allow()


if __name__ == "__main__":
    main()
