---
name: install-tv
description: Install Foyer on the user's Android TV or Google TV and make it the Home screen, guiding them step by step. Use when the user wants to install, set up, or try Foyer on a TV or streaming box.
---

# Install Foyer on a TV

Follow [PROMPT.md](../../../PROMPT.md) from the start. It is the single source of truth for the
install steps, the points where the user has to act on the TV or phone, and the rules.

Before starting:

1. This must run on the user's own computer, on the same network as the TV. If you are in a
   cloud environment that can't reach the user's home network, say so and stop.
2. Check that `adb`, `curl` and `python3` are available. Install with
   `tools/foyer.sh install --latest`, which downloads the signed release and checks it. Build
   from source only if the user asks or there is no release yet, and never install the debug
   build on a TV: it is several times slower.
3. If the user gave an IP address in their message, use it. Otherwise ask for it at the connect
   step.

Throughout: every change to the TV goes through `tools/foyer.sh`, ask before each change, and
if anything looks wrong, use the `rollback-tv` skill.
