---
name: update-screenshots
description: Re-record the README screenshots and the animated GIF of the Foyer app from the real Compose code with Paparazzi. Use after any UI change, or when asked to refresh, regenerate or update the README pictures or animation.
---

# Update the README screenshots and animation

Pictures come from `app/src/test/java/io/github/pedrograu/foyer/ui/ScreenshotTest.kt`, which
renders the real screens at 1080p TV size with invented sample data and procedurally drawn
artwork.

1. **Record each test in its own run.** In a single JVM, image loads in later tests can
   miss the rendered frame:
   ```bash
   for t in home homeApps homeOffline signedOut signIn movies show weather heroTransitions; do
     ./gradlew -q recordPaparazziDebug --tests "*ScreenshotTest.$t"
   done
   ```

2. **Look at every image before copying it**: posters and backgrounds drawn, text not clipped,
   nothing obviously off. Stills are in `app/src/test/snapshots/images/`, the animation
   (an animated PNG) in `app/src/test/snapshots/videos/`. That folder is git-ignored.

3. **Copy the stills** to `docs/images/` under their README names:

   | Test | File |
   |---|---|
   | `home` | `docs/images/home.png` |
   | `homeApps` | `docs/images/apps.png` |
   | `homeOffline` | `docs/images/home-offline.png` |
   | `signedOut` | `docs/images/signed-out.png` |
   | `signIn` | `docs/images/sign-in.png` |
   | `movies` | `docs/images/library.png` |
   | `show` | `docs/images/show.png` |
   | `weather` | `docs/images/weather.png` |

4. **Convert the animation** to a looping GIF with the script next to this skill. It needs only
   Python 3 and Pillow (`python3 -m pip install Pillow` if `python3 -c "import PIL"` fails); no
   ffmpeg. Keep the result under about 2 MB:
   ```bash
   python3 -I .claude/skills/update-screenshots/apng_to_gif.py \
     app/src/test/snapshots/videos/*heroTransitions_hero.png docs/images/home.gif --frames /tmp/foyer-frames
   ```
   `--frames` saves every 12th frame: look at a few to check the transitions actually play
   (focus moves, the background cross-fades, and the Apps row clears it). Too big? Lower
   `--colors` (default 192) or `--width` (default 800).

   Only re-make the GIF when the home screen changed; the other pictures are plain PNGs.

5. **Screens added or removed?** Add a test to `ScreenshotTest` and a row to the README's
   Screens table, with descriptive alt text.

6. Commit the changed files in `docs/images/` together with the UI change that caused them.
