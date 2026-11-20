---
name: rollback-tv
description: Undo the TV Home installation on a TV, restoring the original Home screen and re-enabling everything that was disabled, optionally uninstalling TV Home. Use when the user wants to undo, revert, restore the stock home screen, uninstall TV Home, or when something went wrong during install.
---

# Roll back TV Home on a TV

1. **Connect.** Ask for the TV's IP if you don't have it, and check that USB debugging is still
   on (Developer options). Then:
   ```bash
   tools/tvhome.sh connect <tv-ip>
   TV=<tv-ip>:5555 tools/tvhome.sh status
   ```
   `status` shows the current Home app, the original one, and what the script disabled.
   The saved state is in `~/.tvhome/<device>.state`. Don't edit or delete it.

2. **Ask** whether the user also wants TV Home removed, and confirm before running:
   ```bash
   TV=<tv-ip>:5555 tools/tvhome.sh rollback --yes              # keep TV Home installed
   TV=<tv-ip>:5555 tools/tvhome.sh rollback --uninstall --yes  # also remove it
   ```
   It re-enables the stock launcher first, makes the original Home app the Home screen,
   then re-enables the Google TV setup wizard and anything else it disabled. Don't do these
   steps by hand.

3. **Verify with the user.** Ask them to press Home: the TV's own home screen should appear.
   Then tell them they can turn USB debugging off.

## If there's no saved state

For example, the rollback is running from another computer. `rollback` still re-enables the
known stock launchers and the Google TV setup wizard, and restores the stock launcher as
Home. Tell the user that's what happened.

## If adb can't connect

The user can undo it on the TV itself, from Settings (open it from TV Home's Settings button
or the remote):

1. Settings → Apps → See all apps → **Show system apps** → *Google TV Home* (or *Android TV
   Home*) → **Enable**.
2. On Google TV, re-enable the setup wizard the same way, **after** the Home app.
3. Settings → Apps → TV Home → **Uninstall**.

The order matters: never uninstall TV Home while the stock launcher is still disabled.
