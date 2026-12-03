---
name: update-screenshots
description: Re-record the README screenshots and the animated GIF of the Foyer app from the real Compose code with Paparazzi. Use after any UI change, or when asked to refresh, regenerate or update the README pictures or animation.
---

# Update the README screenshots and animation

`app/src/test/java/io/github/pedrograu/foyer/ui/ScreenshotTest.kt` renders the real screens at
1080p with sample data.

1. **Record each test in its own run** (in one JVM, later tests can miss image loads):
   ```bash
   for t in homeApps homeOffline signIn movies show weather heroTransitions; do
     ./gradlew -q recordPaparazziDebug --tests "*ScreenshotTest.$t"
   done
   ```
2. **Look at every image** in `app/src/test/snapshots/images/` (git-ignored): artwork drawn,
   no clipped text.
3. **Copy** them to `docs/images/`: `homeApps` → `apps.png`, `homeOffline` →
   `home-offline.png`, `signIn` → `sign-in.png`, `movies` → `library.png`, `show` →
   `show.png`, `weather` → `weather.png`.
4. **If the home screen changed**, remake the GIF (needs Pillow; keep it under about 2 MB,
   lower `--colors` or `--width` if not):
   ```bash
   python3 -I .claude/skills/update-screenshots/apng_to_gif.py \
     app/src/test/snapshots/videos/*heroTransitions_hero.png docs/images/home.gif --frames /tmp/foyer-frames
   ```
   Check a few saved frames: focus moves, the background cross-fades.
5. **New screen?** Add a test and a row to the README's Screens table, with alt text.
6. Commit the images with the UI change that caused them.
