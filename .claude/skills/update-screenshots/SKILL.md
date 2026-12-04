---
name: update-screenshots
description: Re-record the README and landing-page screenshots and the home-screen animation, captured from Foyer running on the user's real TV over adb. Use after any UI change, or when asked to refresh, regenerate or update the README pictures or animation.
---

# Update the screenshots and animation

The pictures in `docs/images/` are real captures from a TV running the latest Foyer; the
README and the landing page (`site/index.html`, which gets `docs/images/` at deploy) share
them. Only `sign-in.png` and `home-offline.png` are Paparazzi renders
(`ScreenshotTest.signIn`, `homeOffline`), because they need a signed-out or offline TV.

Capturing only reads the screen and sends remote keys; it changes nothing on the TV. Make sure
the TV runs the build with the UI change (the `install` step of `tools/foyer.sh`, asked first).

1. **Find the TV**: `adb devices` (connect with `adb connect <ip>:5555` if needed).
2. **Capture** each screen at 1920×1080, moving with `adb shell input keyevent DPAD_*`,
   `DPAD_CENTER` and `BACK`, waiting ~2.5 s for artwork, then
   `adb exec-out screencap -p > shot.png`. Look at every picture.
   - `apps.jpg`: the panel (Up from the top bar), with a card behind it.
   - `library.jpg`: a library tab, focus on a Continue Watching card.
   - `library-all.jpg`: further down the same tab, the All shows grid with filters and A–Z.
   - `show.jpg`: a show page. Open a **show** (from the grid), not an episode: OK on an
     episode starts playing in Plex.
   - `weather.jpg`: the weather screen (Up from the panel's weather card).
3. **Save** as JPEG with Pillow (`quality=88, optimize=True, progressive=True`).
4. **Animation** (`home.webp`, animated WebP: far better colour per byte than GIF, which
   runs to 10–30 MB here). From Home's first Continue Watching card:
   ```bash
   adb shell screenrecord --size 1280x720 --bit-rate 16000000 --time-limit 26 /data/local/tmp/foyer-demo.mp4 &
   # meanwhile: Right ×3, Down, Right ×2, about 2.2 s apart
   adb pull /data/local/tmp/foyer-demo.mp4 demo.mp4 && adb shell rm /data/local/tmp/foyer-demo.mp4
   swift .claude/skills/update-screenshots/frames.swift demo.mp4 frames 15
   python3 -I .claude/skills/update-screenshots/frames_to_webp.py frames <first> <last> docs/images/home.webp
   ```
   Pick `<first>`/`<last>` from a contact sheet to cut the still start and any stray end.
   Keep it under about 5 MB. Don't install ffmpeg for this.
5. **Alt text**: rewrite it in the README's Screens table and in `site/index.html` to match
   what the new pictures show.
6. Commit the images with the UI change that caused them.
