#!/usr/bin/env python3
"""
Antigravity SessionStart Hook for card-collectionJava.
Injects a concise 1-line workspace git branch and dirty-file summary once per session.
"""
import json
import os
import subprocess
import sys


def main() -> None:
    try:
        payload = json.load(sys.stdin)
    except Exception:
        payload = {}

    cwd = payload.get("cwd") or os.getcwd()

    branch = ""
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
                branch = out
                break
        except Exception:
            continue
    if not branch:
        print(json.dumps({}))
        sys.exit(0)

    parts = [f"Workspace git branch: {branch}."]
    if branch == "main":
        parts.append(
            "WARNING: On main — checkout feat/*, fix/*, or chore/* before editing."
        )

    try:
        status_out = subprocess.check_output(
            ["git", "status", "--porcelain"],
            cwd=cwd,
            stderr=subprocess.DEVNULL,
            text=True,
            timeout=2,
        )
        dirty_paths = []
        for line in status_out.splitlines():
            if len(line) >= 4:
                dirty_paths.append(line[3:].strip())
        if dirty_paths:
            shown = ", ".join(dirty_paths[:6])
            suffix = (
                f" (+{len(dirty_paths) - 6} more)" if len(dirty_paths) > 6 else ""
            )
            parts.append(
                f"Pre-existing dirty/untracked files (do not stage or revert): {shown}{suffix}."
            )
    except Exception:
        pass

    msg = " ".join(parts)
    print(json.dumps({"injectSteps": [{"systemMessage": {"systemMessage": msg}}]}))
    sys.exit(0)


if __name__ == "__main__":
    main()
