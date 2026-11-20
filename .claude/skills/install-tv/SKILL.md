---
name: install-tv
description: Install TV Home on the user's Android TV or Google TV and make it the Home screen, guiding them step by step. Use when the user wants to install, set up, or try TV Home on a TV or streaming box.
---

# Install TV Home on a TV

Follow [PROMPT.md](../../../PROMPT.md) from the start. It is the single source of truth for the
install steps, the points where the user has to act on the TV or phone, and the rules.

Before starting:

1. This must run on the user's own computer, on the same network as the TV. If you are in a
   cloud environment that can't reach the user's home network, say so and stop.
2. Check that `adb` is available (`command -v adb`), and find the APK
   (`app/build/outputs/apk/release/app-release.apk` from `./gradlew assembleRelease`, or a path
   the user gives). Don't install the debug build on a TV: it is several times slower.
3. If the user gave an IP address in their message, use it. Otherwise ask for it at the connect
   step.

Throughout: every change to the TV goes through `tools/tvhome.sh`, ask before each change, and
if anything looks wrong, use the `rollback-tv` skill.
