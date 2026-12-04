---
name: rollback-tv
description: Undo the Foyer installation on a TV, restoring the original Home screen and re-enabling everything that was disabled, optionally uninstalling Foyer. Use when the user wants to undo, revert, restore the stock home screen, uninstall Foyer, or when something went wrong during install.
---

# Roll back Foyer on a TV

1. Ask for the TV's IP and check that USB debugging is still on. Then:
   ```bash
   tools/foyer.sh connect <tv-ip>
   TV=<tv-ip>:5555 tools/foyer.sh status     # current and original Home, what was disabled
   ```
2. Ask whether to also remove Foyer, and confirm before running one of:
   ```bash
   TV=<tv-ip>:5555 tools/foyer.sh rollback --yes
   TV=<tv-ip>:5555 tools/foyer.sh rollback --uninstall --yes
   ```
   It restores everything in the safe order. Don't do any step by hand, and don't edit or
   delete `~/.foyer/`. The TV keeps its own copy of the saved state, so this works from
   another computer too. Only if `status` shows no original Home (the TV was set up with an
   older `foyer.sh` on another computer), it re-enables the known stock launchers and setup
   wizard; tell the user.
3. Ask the user to press Home: the TV's own home screen should appear. Then they can turn USB
   debugging off.

If adb can't connect, walk the user through
[undo without a computer](../../../PROMPT.md#without-a-computer). The order matters: never
uninstall Foyer while the stock launcher is still disabled.
