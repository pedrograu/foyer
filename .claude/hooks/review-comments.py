"""PreToolUse hook on Bash: before Claude's first `git commit` of a change, show it the comment
lines the change adds. Committing again with the same comments goes through."""
import hashlib
import json
import os
import re
import subprocess
import sys

PATTERNS = {
    ".kt": re.compile(r"^\s*(//|/\*|\*)|\s//\s"),
    ".kts": re.compile(r"^\s*(//|/\*|\*)|\s//\s"),
    ".sh": re.compile(r"^\s*#(?!!)|\s#\s"),
    ".xml": re.compile(r"<!--"),
}

command = json.load(sys.stdin).get("tool_input", {}).get("command", "")
if not re.search(r"\bgit\b[^;&|]*\bcommit\b", command):
    sys.exit(0)


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True).stdout


added = []
path = None
for line in git("diff", "HEAD", "-U0", "--no-color").splitlines():
    if line.startswith("+++ "):
        path = line[6:] if line.startswith("+++ b/") else None
    elif line.startswith("+") and path:
        pattern = PATTERNS.get(os.path.splitext(path)[1])
        if pattern and pattern.search(line[1:]):
            added.append(f"{path}: {line[1:].strip()}")
for path in git("ls-files", "--others", "--exclude-standard").splitlines():
    pattern = PATTERNS.get(os.path.splitext(path)[1])
    if pattern and os.path.isfile(path):
        with open(path, errors="replace") as f:
            added += [f"{path}: {l.strip()}" for l in f if pattern.search(l)]
if not added:
    sys.exit(0)

seen = os.path.join(git("rev-parse", "--git-dir").strip(), "claude-reviewed-comments")
digest = hashlib.sha256("\n".join(added).encode()).hexdigest()
if os.path.exists(seen) and open(seen).read() == digest:
    sys.exit(0)
with open(seen, "w") as f:
    f.write(digest)

listing = "\n".join(f"  {line}" for line in added[:30])
print(json.dumps({"hookSpecificOutput": {
    "hookEventName": "PreToolUse",
    "permissionDecision": "deny",
    "permissionDecisionReason": (
        f"Not committed yet. This change adds these comments:\n{listing}\n"
        "AGENTS.md: comment only what the code can't say (a platform quirk, a safety order). "
        "Delete every one that restates or explains the code, then commit again. "
        "If all that remain are needed, commit again unchanged."
    ),
}}))
