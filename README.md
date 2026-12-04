# Foyer

An ad-free home screen for Android TV and Google TV that puts your Plex library first.

![Moving through Continue Watching and Recently Added: the background art, details and screen colours change with each focused title, rows move up as you go down, and the Apps row clears the background](docs/images/home.gif)

- **Plex on the home screen**: Continue Watching, Recently Added, a tab per library, show pages
  and search.
- **Your apps and the weather** one press away.
- **Nothing else**: no ads, no recommendations, no tracking.

## Install

You need an Android TV or Google TV (Android 8.0+) and a Plex Media Server with the Plex app
on the TV.

### From the TV

1. In the Play Store, open your profile → **Play Protect** and turn off **Scan apps with Play
   Protect**. Google blocks apps from outside the Play Store that use a Home button service.
2. In the [Downloader](https://aftvnews.com/downloader) app, enter code **4806552** and
   install. If it stays on "Redirecting…", enter
   `github.com/pedrograu/foyer/releases/latest/download/foyer.apk` instead.
3. Turn **Scan apps with Play Protect** back on.
4. Open Foyer (at the end of your Apps) and sign in with the code at plex.tv/link.
5. Press **Up**, then **☰ → Make Foyer the Home screen**. It walks you through turning on USB
   debugging; after that, Home on the remote opens Foyer.

To remove Foyer, uninstall it from Settings → Apps; the TV's own Home screen comes back.

### From a computer

No Play Protect change needed. Turn on USB debugging on the TV, then either:

**With an AI agent**: clone this repository, open it in one (for example
[Claude Code](https://claude.com/claude-code)) and say:

> Follow PROMPT.md to install Foyer on my TV.

It tells you what to press on the TV and asks before each change. In Claude Code you can also
type **`/install-tv`**, and **`/rollback-tv`** to undo.

**By hand**, on the same network as the TV:

```bash
tools/foyer.sh connect 192.168.1.50      # your TV's IP; choose "Allow" on the TV
export TV=192.168.1.50:5555
tools/foyer.sh install --latest          # open Foyer from Apps and sign in to try it
tools/foyer.sh home                      # make it the Home screen
```

[PROMPT.md](PROMPT.md) has every step in detail.

Releases are on [GitHub](https://github.com/pedrograu/foyer/releases/latest), all signed with
one key; `foyer.sh` refuses any other ([fingerprint](docs/DESIGN.md#release-signing)).

## Undo

```bash
tools/foyer.sh rollback                  # original Home screen back
tools/foyer.sh rollback --uninstall      # same, and removes Foyer
```

No computer at hand? See [undo without a computer](PROMPT.md#without-a-computer).

## Screens

| | |
|---|---|
| ![The apps panel pulled down over the top of the home screen: the weather now and the next four days, then six app icons with their names and a menu button, with the home screen pushed down and dimmed below](docs/images/apps.png) | ![Sign-in screen showing a 4-character code to enter at plex.tv/link](docs/images/sign-in.png) |
| **Your apps**: Up from the top bar, or the Home button. | **Sign in** with a code at plex.tv/link. |
| ![A library tab: the focused movie's title and background art above its Continue Watching and Recently Added rows](docs/images/library.png) | ![A show page: the show's details, a "Resume S2 · E5" button, season pills and the season's episodes](docs/images/show.png) |
| **A library tab**: its rows, then everything A–Z. | **A show page**: resume, or pick an episode. |
| ![The weather screen: light rain at 14° over a rainy sky, details for rain, wind, humidity, UV, sunrise and sunset, today's temperature curve with rain bars and a "Now" line, and a strip of seven days](docs/images/weather.png) | ![Home screen while the server is offline, with a red "Offline · showing saved rows" label](docs/images/home-offline.png) |
| **The weather**: the week, hour by hour. | **Server off**: rows come from the cache. |

## FAQ

### Where are the settings?

Menu → Foyer settings: libraries, Plex server, weather place, sign
out.

### Do I need a computer?

Usually not. Google TV only lets the Home screen change over adb, and Foyer can use the TV's
own (Menu → Make Foyer the Home screen). A computer is needed only if the TV offers just
wireless debugging with a pairing code.
Turn USB debugging off afterwards either way.

### Can I go back to my old Home screen?

Yes. `rollback` puts back exactly what was there, from
any computer, and you can also [undo it from the TV's Settings](PROMPT.md#without-a-computer).

### The old Home screen keeps coming back

Choose Menu → Make Foyer the Home screen again: it turns on Foyer's Home button. On Google TV,
hold Home for its side panel. Android may say the Home button can "observe your actions": it only
watches for Home and the TV's own Home screen, and never reads the screen.

### Do I give Foyer my Plex password?

No. You sign in with a code at plex.tv/link, and titles
play in the Plex app.

### Can I use a server a friend shares with me?

Yes: Menu → Foyer settings → Plex server.

### How do I update?

Foyer checks for a new version once a day. When there is one, choose **Menu → Update Foyer**
and confirm. Menu → Foyer settings → Check for updates looks right away. From a computer,
`tools/foyer.sh install --latest` also works. You stay signed in either way.

### What does it connect to?

plex.tv, your Plex server, and for the weather Open-Meteo and
ipapi.co. No tracking. Signing out deletes the token, rows and images from the TV; to revoke
access on Plex's side too, remove "Foyer" at plex.tv → Account → Authorized Devices.

### Will it work on my TV?

Any Android TV or Google TV, TV or streaming box, with Android 8.0
or newer.

## Development

```bash
./gradlew testDebugUnitTest assembleRelease  # needs JDK 17–21 and Android SDK 35
tools/test/run.sh                            # tests foyer.sh against a simulated TV
tools/release.sh [--publish]                 # signed release
```

Architecture and security: [docs/DESIGN.md](docs/DESIGN.md).

## License

Copyright (C) 2026 pedrograu

Foyer is free software under the [GNU General Public License v3.0](LICENSE). You may use,
change and share it; any version you distribute, changed or not, must be GPL-3.0 too, with its
source code.
