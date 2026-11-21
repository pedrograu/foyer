# TV Home

A small, ad-free home screen for Android TV and Google TV, built around Plex.

![Moving through Continue Watching and Recently Added: the background art, details and screen colours change with each focused title, rows move up as you go down, and the Apps row clears the background](docs/images/home.gif)

- **Your Plex library first**: Continue Watching, Recently Added and Recently Released as wide
  cards, with the focused title's background art, logo, details and summary. The screen's
  colours follow the art.
- **A tab per Plex library** (movies and TV): the same rows for that library, then the whole
  library as posters, A–Z, with a letter strip to jump and filters for unwatched titles and
  decades. Choose which libraries appear in Menu → Libraries.
- **Show pages**: a show's seasons and episodes, with one button to resume or play the next
  episode.
- **Search** your Plex library (🔍 in the top bar), and **hold OK on a title** to play it from the
  beginning, mark it watched or unwatched, or go to its show.
- **TV inputs**: on TVs with HDMI inputs, switch to them from the menu (☰ → Inputs).
- **Your apps**: your favourites as icons in the top bar, and all of them in a row.
- **Nothing else**: no ads, no Google recommendations, no tracking. It only talks to `plex.tv`
  (to sign in) and to your own Plex server.

Status: **v0.2**, tested on one Google TV.

## Requirements

- An **Android TV or Google TV** with Android 8.0 or newer. TVs and streaming boxes both work.
- A **Plex Media Server**, and the Plex app on the TV to play titles.
- A computer on the same network as the TV, for the one-time setup, with:
  - **adb** (Android platform-tools, a small download) to talk to the TV;
  - **JDK 17–21** and the **Android SDK** (platform 35, about 1–2 GB) to build the app.

  With the one-prompt install, the agent checks for these and offers to install whatever is
  missing.

## Install with one prompt

Open this repository in an AI coding agent on your computer (for example
[Claude Code](https://claude.com/claude-code)) and say:

> Follow PROMPT.md to install TV Home on my TV.

The agent walks you through it. It tells you when to press something on the TV or your phone,
and asks before each change. [PROMPT.md](PROMPT.md) has the full instructions it follows.

In Claude Code you can also type **`/install-tv`**, and **`/rollback-tv`** to undo.

## Install by hand

1. On the TV, turn on **Developer options** (Settings → Device Preferences → About → select
   **Build** 7 times), then **USB debugging** in Developer options. Note the TV's IP address.
2. Install [adb](https://developer.android.com/tools/releases/platform-tools) on your computer.
3. Run, from this folder:

```bash
tools/tvhome.sh connect 192.168.1.50         # your TV's IP; choose "Allow" on the TV
export TV=192.168.1.50:5555
tools/tvhome.sh check                        # what's on the TV, and any warnings
tools/tvhome.sh install                      # installs TV Home; your Home screen doesn't change yet
```

4. Open **TV Home** from the TV's Apps list, choose **Sign in to Plex**, and enter the code at
   **plex.tv/link** on your phone. Check that everything works.
5. Make it your Home screen:

```bash
tools/tvhome.sh home                         # TV Home becomes the Home screen
tools/tvhome.sh lock                         # only if the old Home screen keeps coming back
```

6. Turn **USB debugging** off again.

The script saves your TV's original setup before changing anything (in `~/.tvhome/`), and
does every step in the safe order for your system.

## Undo

**With the computer**, one command puts everything back as it was:

```bash
tools/tvhome.sh rollback                     # original Home screen back; TV Home stays installed
tools/tvhome.sh rollback --uninstall         # same, and removes TV Home
```

It re-enables everything `lock` disabled (stock launcher first) and makes your original Home
app the Home screen again. USB debugging must be on.

**Without a computer**, using the TV's own Settings. You can open Settings from TV Home's
Settings button or the remote's settings button.

- **If you didn't run `lock`**: Settings → Apps → TV Home → **Uninstall**. The TV goes back to
  its own Home screen.
- **If you ran `lock`**: first Settings → Apps → See all apps → **Show system apps** → *Google TV
  Home* (or *Android TV Home*) → **Enable**. Only then uninstall TV Home. On Google TV, also
  re-enable the setup wizard the same way, after the Home app. Its name in the list varies;
  `tools/tvhome.sh status` shows the package (`com.google.android.tungsten.setupwraith`).

## Screens

| | |
|---|---|
| ![Sign-in screen showing a 4-character code to enter at plex.tv/link](docs/images/sign-in.png) | ![Signed-out home screen with a "Sign in to Plex" button above the Apps row](docs/images/signed-out.png) |
| **Sign in** with a code at plex.tv/link: no password typed on the TV. | **Signed out**: apps still work; one button to connect Plex. |
| ![A library tab: the focused movie's title and background art above its Continue Watching and Recently Added rows](docs/images/library.png) | ![Home screen while the server is offline, with a red "Offline · showing saved rows" label](docs/images/home-offline.png) |
| **A library tab**: its own rows, then everything A–Z, with filters and a letter strip. | **Server off**: rows, artwork and backgrounds come from the local cache. |
| ![A show page: the show's details, a "Resume S2 · E5" button, season pills and the season's episodes](docs/images/show.png) | |
| **A show page**: resume with one button, or pick a season and an episode. | |

The pictures are rendered from the app's real code. Titles and artwork are sample data.

## Good to know

- **Plex over HTTPS only.** Your Plex token is only sent over encrypted connections. Plex
  provides them through `*.plex.direct` addresses. If your router blocks those ("DNS
  rebinding protection"), allow `plex.direct` in its settings.
- **Choose your top-bar apps** (6 places): select a **+** to add an app. Hold OK on an app to
  mark it, then Left/Right to move it, Down to remove it, OK when done.
- **Signing out** ("Sign out of Plex" in the Menu) deletes the tokens, the saved rows and
  the cached images from the TV. To also revoke access on Plex's side, remove "TV Home" at
  plex.tv → Account → Authorized Devices.
- **Light on memory**: rows are saved in a small database and images are pre-downloaded and kept
  small, so it stays quick on 1–2 GB devices. Details in [docs/DESIGN.md](docs/DESIGN.md).

## Development

Requirements: JDK 17–21 and the Android SDK, platform 35.

```bash
./gradlew testDebugUnitTest assembleRelease  # app tests + APK in app/build/outputs/apk/release/
tools/test/run.sh                            # tests tools/tvhome.sh against a simulated TV
```

Screenshots and the animation come from `ScreenshotTest`
([Paparazzi](https://github.com/cashapp/paparazzi)). Record one at a time, then convert the
animation:

```bash
./gradlew recordPaparazziDebug --tests '*ScreenshotTest.heroTransitions'
ffmpeg -i app/src/test/snapshots/videos/*heroTransitions_hero.png \
  -vf "fps=12,scale=800:-1:flags=lanczos,split[a][b];[a]palettegen=max_colors=192:stats_mode=diff[p];[b][p]paletteuse=dither=bayer:bayer_scale=4:diff_mode=rectangle" \
  -loop 0 docs/images/home.gif
```
