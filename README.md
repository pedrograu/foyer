# Foyer

A small, ad-free home screen for Android TV and Google TV, built around Plex.

![Moving through Continue Watching and Recently Added: the background art, details and screen colours change with each focused title, rows move up as you go down, and the Apps row clears the background](docs/images/home.gif)

- **Your Plex library first**: Continue Watching, Recently Added and Recently Released as wide
  cards, with the focused title's background art, logo, details and summary. The screen's
  colours follow the art.
- **A tab per Plex library** (movies and TV): the same rows for that library, then the whole
  library as posters, A–Z, with a letter strip to jump and filters for unwatched titles and
  decades. Choose which libraries appear in Menu → Foyer settings → Libraries, and switch
  to a server a friend shares with you in Menu → Foyer settings → Plex server.
- **Show pages**: a show's seasons and episodes, with one button to resume or play the next
  episode.
- **Search** your Plex library (🔍 at the right of the top bar), and **hold OK on a title** to play it from the
  beginning, mark it watched or unwatched, or go to its show.
- **TV inputs**: on TVs with HDMI inputs, switch to them from the menu (☰ → Inputs).
- **Your apps, one press away**: press Up from the top bar and the screen slides down to show
  your favourite apps, with the weather and the next four days above them. The remote's Home
  button opens it with your first app focused, so Home then OK opens it. All your apps are also
  in a row at the bottom, and your first one sits at the left of the top bar.
- **The weather**: press Up once more for the full-screen forecast: move through the next 7
  days to see each one hour by hour, with rain, wind, UV, sunrise and sunset. The city is guessed from your internet address; set yours in Menu → Foyer settings →
  Weather.
- **Nothing else**: no ads, no Google recommendations, no tracking. It talks to `plex.tv` (to
  sign in), your own Plex server, and, for the weather, Open-Meteo and ipapi.co (no account,
  nothing about you but the place).

Status: **v0.2**, tested on Google TV and Android TV.

## Requirements

- An **Android TV or Google TV** with Android 8.0 or newer. TVs and streaming boxes both work.
- A **Plex Media Server**, and the Plex app on the TV to play titles.
- A computer on the same network as the TV, for the one-time setup, with **adb** (Android
  platform-tools), `curl` and Python 3. With the one-prompt install, the agent checks for
  these and offers to install whatever is missing.

## Install

Foyer is published as a signed APK on
[GitHub Releases](https://github.com/pedrograu/foyer/releases/latest). You install it from a
computer with `tools/foyer.sh`, which downloads the newest release, checks it and installs it
over adb. A computer is needed because Google TV only lets the Home screen change over adb
([why](docs/DESIGN.md)).

Get the scripts with `git clone https://github.com/pedrograu/foyer.git`, or **Code → Download
ZIP** on GitHub.

Every release is signed with the same key. `foyer.sh` refuses an APK signed with any other.
SHA-256 certificate fingerprint:

```
DB:A7:A2:B0:AE:8E:D0:33:63:20:AA:8A:EC:C9:D5:7D:5F:62:8A:26:08:4B:4E:9F:FC:B7:1D:99:25:51:C5:4E
```

### With one prompt

Open this repository in an AI coding agent on your computer (for example
[Claude Code](https://claude.com/claude-code)) and say:

> Follow PROMPT.md to install Foyer on my TV.

The agent walks you through it. It tells you when to press something on the TV or your phone,
and asks before each change. [PROMPT.md](PROMPT.md) has the full instructions it follows.

In Claude Code you can also type **`/install-tv`**, and **`/rollback-tv`** to undo.

### By hand

1. On the TV, turn on **Developer options** (Settings → Device Preferences → About → select
   **Build** 7 times), then **USB debugging** in Developer options. Note the TV's IP address.
2. Install [adb](https://developer.android.com/tools/releases/platform-tools) on your computer.
3. Run, from this folder:

```bash
tools/foyer.sh connect 192.168.1.50          # your TV's IP; choose "Allow" on the TV
export TV=192.168.1.50:5555
tools/foyer.sh check                         # what's on the TV, and any warnings
tools/foyer.sh install --latest              # downloads, checks and installs Foyer; Home doesn't change yet
```

4. Open **Foyer** from the TV's Apps list, choose **Sign in to Plex**, and enter the code at
   **plex.tv/link** on your phone. Check that everything works.
5. Make it your Home screen:

```bash
tools/foyer.sh home                          # Foyer becomes the Home screen
tools/foyer.sh lock                          # only if the old Home screen keeps coming back
```

6. Turn **USB debugging** off again.

The script saves your TV's original setup before changing anything (in `~/.foyer/`), and
does every step in the safe order for your system.

### Update

Run `tools/foyer.sh install --latest` again (USB debugging on). It installs over the current
version and keeps your Plex sign-in.

## Undo

**With the computer**, one command puts everything back as it was:

```bash
tools/foyer.sh rollback                      # original Home screen back; Foyer stays installed
tools/foyer.sh rollback --uninstall          # same, and removes Foyer
```

It re-enables everything `lock` disabled (stock launcher first) and makes your original Home
app the Home screen again. USB debugging must be on.

**Without a computer**, using the TV's own Settings. You can open Settings from Foyer's
Settings button or the remote's settings button.

- **If you didn't run `lock`**: Settings → Apps → Foyer → **Uninstall**. The TV goes back to
  its own Home screen.
- **If you ran `lock`**: first Settings → Apps → See all apps → **Show system apps** → *Google TV
  Home* (or *Android TV Home*) → **Enable**. Only then uninstall Foyer. On Google TV, also
  re-enable the setup wizard the same way, after the Home app. Its name in the list varies;
  `tools/foyer.sh status` shows the package (`com.google.android.tungsten.setupwraith`).

## Screens

| | |
|---|---|
| ![The apps panel pulled down over the top of the home screen: the weather now and the next four days, then six app icons with their names and a menu button, with the home screen pushed down and dimmed below](docs/images/apps.png) | ![Sign-in screen showing a 4-character code to enter at plex.tv/link](docs/images/sign-in.png) |
| **Your apps**: Up from the top bar (or the Home button) brings them down with the weather. | **Sign in** with a code at plex.tv/link: no password typed on the TV. |
| ![Signed-out home screen with a "Sign in to Plex" button above the Apps row](docs/images/signed-out.png) | ![Home screen while the server is offline, with a red "Offline · showing saved rows" label](docs/images/home-offline.png) |
| **Signed out**: apps still work; one button to connect Plex. | **Server off**: rows, artwork and backgrounds come from the local cache. |
| ![A library tab: the focused movie's title and background art above its Continue Watching and Recently Added rows](docs/images/library.png) | ![A show page: the show's details, a "Resume S2 · E5" button, season pills and the season's episodes](docs/images/show.png) |
| **A library tab**: its own rows, then everything A–Z, with filters and a letter strip. | **A show page**: resume with one button, or pick a season and an episode. |
| ![The weather screen: light rain at 14° over a rainy sky, details for rain, wind, humidity, UV, sunrise and sunset, today's temperature curve with rain bars and a "Now" line, and a strip of seven days](docs/images/weather.png) | |
| **The weather**: Up from the apps panel's weather, then Left and Right to move through the week. | |

The pictures are rendered from the app's real code. Titles and artwork are sample data.

## Good to know

- **Plex over HTTPS only.** Your Plex token is only sent over encrypted connections. Plex
  provides them through `*.plex.direct` addresses. If your router blocks those ("DNS
  rebinding protection"), allow `plex.direct` in its settings.
- **Choose your top-bar apps** (6 places): select a **+** to add an app. Hold OK on an app to
  mark it, then Left/Right to move it, Down to remove it, OK when done.
- **Signing out** (Menu → Foyer settings → "Sign out of Plex") deletes the tokens, the saved rows and
  the cached images from the TV. To also revoke access on Plex's side, remove "Foyer" at
  plex.tv → Account → Authorized Devices.
- **Light on memory**: made to stay quick on 1–2 GB devices ([how](docs/DESIGN.md)).

## Development

Needs JDK 17–21 and the Android SDK (platform 35, about 1–2 GB).

```bash
./gradlew testDebugUnitTest assembleRelease  # app tests + APK in app/build/outputs/apk/release/
tools/test/run.sh                            # tests tools/foyer.sh against a simulated TV
tools/release.sh [--publish]                 # tests, signed APK in build/release/, publish
```

Architecture and security: [docs/DESIGN.md](docs/DESIGN.md). The README pictures are rendered
from the app's code; to refresh them, follow [update-screenshots](.claude/skills/update-screenshots/SKILL.md).

## License

[MIT](LICENSE)
