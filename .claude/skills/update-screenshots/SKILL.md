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
   for t in home homeOffline signedOut signIn movies show weather heroTransitions; do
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
   | `homeOffline` | `docs/images/home-offline.png` |
   | `signedOut` | `docs/images/signed-out.png` |
   | `signIn` | `docs/images/sign-in.png` |
   | `movies` | `docs/images/library.png` |
   | `show` | `docs/images/show.png` |
   | `weather` | `docs/images/weather.png` |

4. **Convert the animation** to a looping GIF (keep it under about 2 MB):
   ```bash
   ffmpeg -y -i app/src/test/snapshots/videos/*heroTransitions_hero.png \
     -vf "fps=12,scale=800:-1:flags=lanczos,split[a][b];[a]palettegen=max_colors=192:stats_mode=diff[p];[b][p]paletteuse=dither=bayer:bayer_scale=4:diff_mode=rectangle" \
     -loop 0 docs/images/home.gif
   ```
   Extract a few frames (`ffmpeg -i … frames/f%03d.png`) to check the transitions actually
   play: focus moves, the background cross-fades, and the Apps row clears it.

5. **Screens added or removed?** Add a test to `ScreenshotTest` and a row to the README's
   Screens table, with descriptive alt text.

6. Commit the changed files in `docs/images/` together with the UI change that caused them.
