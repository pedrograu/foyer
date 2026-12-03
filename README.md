# Foyer

An ad-free home screen for Android TV and Google TV that puts your Plex library first.

![Moving through Continue Watching and Recently Added: the background art, details and screen colours change with each focused title, rows move up as you go down, and the Apps row clears the background](docs/images/home.gif)

- **Plex on the home screen**: Continue Watching, Recently Added, a tab per library, show pages
  and search.
- **Your apps and the weather** one press away.
- **Nothing else**: no ads, no recommendations, no tracking.

Status: **v0.2**, tested on Google TV and Android TV.

## Install

You need an Android TV or Google TV (Android 8.0+), a Plex Media Server with the Plex app on
the TV, and a computer on the same network. A computer is needed because Google TV only lets
the Home screen change over adb ([why](docs/DESIGN.md)).

Clone this repository, open it in an AI coding agent (for example
[Claude Code](https://claude.com/claude-code)) and say:

> Follow PROMPT.md to install Foyer on my TV.

It tells you what to press on the TV and asks before each change. In Claude Code you can also
type **`/install-tv`**, and **`/rollback-tv`** to undo.

**By hand**: turn on USB debugging on the TV, then:

```bash
tools/foyer.sh connect 192.168.1.50      # your TV's IP; choose "Allow" on the TV
export TV=192.168.1.50:5555
tools/foyer.sh install --latest          # open Foyer from Apps and sign in to try it
tools/foyer.sh home                      # make it the Home screen
```

[PROMPT.md](PROMPT.md) has every step in detail. Run `install --latest` again to update.

Releases are on [GitHub](https://github.com/pedrograu/foyer/releases/latest), all signed with
one key; `foyer.sh` refuses any other. SHA-256 certificate fingerprint:

```
DB:A7:A2:B0:AE:8E:D0:33:63:20:AA:8A:EC:C9:D5:7D:5F:62:8A:26:08:4B:4E:9F:FC:B7:1D:99:25:51:C5:4E
```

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

## Good to know

- **Plex over HTTPS only**, through `*.plex.direct` addresses. If your router blocks them
  ("DNS rebinding protection"), allow `plex.direct` in its settings.
- **Settings** are in Menu → Foyer settings: libraries, Plex server, weather place, sign out.

## FAQ

**Why do I need a computer?** Google TV only lets the Home screen change over adb. You need it
once to install, and again to update; turn USB debugging off afterwards.

**Can I go back to my old Home screen?** Yes. `rollback` puts back exactly what was there, and
you can also [undo it from the TV's Settings](PROMPT.md#without-a-computer).

**The old Home screen keeps coming back.** Run `tools/foyer.sh lock`. It disables the stock
launcher; `rollback` turns it back on.

**Do I give Foyer my Plex password?** No. You sign in with a code at plex.tv/link, and titles
play in the Plex app.

**Can I use a server a friend shares with me?** Yes: Menu → Foyer settings → Plex server.

**How do I change the top-bar apps?** Select a **+** to add one. Hold OK on an app, then
Left/Right to move it, Down to remove it, OK when done.

**How do I update?** Run `tools/foyer.sh install --latest` again. You stay signed in.

**What does it connect to?** plex.tv, your Plex server, and for the weather Open-Meteo and
ipapi.co. No tracking. Signing out deletes the token, rows and images from the TV; to revoke
access on Plex's side too, remove "Foyer" at plex.tv → Account → Authorized Devices.

**Will it work on my TV?** Any Android TV or Google TV, TV or streaming box, with Android 8.0
or newer.

## Development

```bash
./gradlew testDebugUnitTest assembleRelease  # needs JDK 17–21 and Android SDK 35
tools/test/run.sh                            # tests foyer.sh against a simulated TV
tools/release.sh [--publish]                 # signed release
```

Architecture and security: [docs/DESIGN.md](docs/DESIGN.md).

## License

[MIT](LICENSE)
