# AGENTS.md

Instructions for coding agents working in this repository.

## What this is

Foyer: a small, ad-free home screen (launcher) for Android TV / Google TV, built around Plex.
Kotlin + Jetpack Compose for TV, minSdk 26. User-facing docs: [README.md](README.md).
Architecture and security notes: [docs/DESIGN.md](docs/DESIGN.md).

| Path | What |
|---|---|
| `app/src/main/java/io/github/pedrograu/foyer/` | The app |
| `  plex/` | plex.tv sign-in, server API, JSON parsing, image URLs, opening titles in Plex |
| `  data/` | Room (SQLite) cache of the Plex rows |
| `  weather/` | Weather by the clock: Open-Meteo, place guessed by ipapi.co or chosen in settings |
| `  security/TokenStore.kt` | Keystore-encrypted token storage |
| `  net/Http.kt` | Shared HTTP client; adds the Plex token as a header |
| `  ui/` | Home screen (hero + rows), sign-in screen |
| `app/src/test/` | Unit tests and Paparazzi screenshot tests |
| `tools/foyer.sh` | The only way to change a TV: connect, check, install, home, lock, rollback |
| `tools/test/` | Tests for `foyer.sh` against a simulated TV |
| `PROMPT.md` | Step-by-step install guide for agents that run on the user's computer |
| `docs/images/` | README screenshots and animation |

## Commands

```bash
./gradlew testDebugUnitTest assembleDebug    # unit + screenshot tests, debug APK
./gradlew assembleRelease                    # R8-shrunk release build, the one to install on a TV
tools/test/run.sh                            # foyer.sh against a fake TV
```

The build needs JDK 17–21 and the Android SDK (platform 35) via `ANDROID_HOME` or
`local.properties`. Run the relevant tests before every commit.

## Rules

**Git: trunk-based**
- `main` is the only long-lived branch. Commit small, complete changes straight to `main`
  and push them; don't keep feature branches.
- If a branch is unavoidable, keep it short-lived: merge it into `main` the same day and
  delete it.
- Keep `main` releasable: run the relevant tests before every push. Hide unfinished
  features behind a switch rather than holding them on a branch.

**Security**
- Never log, print, display, commit or put in a URL a Plex token. Tokens live only in
  `TokenStore`, and reach the server only as an `X-Plex-Token` header added by
  `PlexAuthInterceptor`, over HTTPS, to the selected server's host.
- Image URLs (`PlexImages`) must stay token-free: they are cache keys and get stored.
- Never ask the user for their Plex password or token. Sign-in is the plex.tv/link code flow.
- Keep `allowBackup="false"` and `usesCleartextTraffic="false"`.

**Changing a TV**
- Only through `tools/foyer.sh`. Never run `pm disable-user`, `pm enable`, `pm uninstall` or
  `cmd role` by hand: the script records the original state and enforces the safe order.
  Disable the Google TV setup wizard before the launcher; roll back with the launcher first.
- Never delete `~/.foyer/`: rollback depends on it.
- Ask the user before each `install`, `home`, `lock` or `rollback`.
- Changing `foyer.sh`? Add a case to `tools/test/run.sh` (and `fake-adb.sh` if needed).

**Comments**
- Write code that explains itself: clear names, small functions. Don't add a comment by default.
- Comment only what the code can't say: why something non-obvious is done (a platform quirk,
  a safety order, a workaround). Never restate what a name or a line already says.

**App conventions**
- Data flows **server → SQLite → screen**: a refresh writes rows to Room; the UI observes
  Room. A new row type gets its own source, a row name in `data/Rows`, and a row in
  `HomeScreen`.
- Low-RAM devices (1–2 GB) are the target. Decode images at a fixed small size
  (`PlexImages.CARD_*`, `BACKDROP_*`), prefetch to disk, keep the memory cache small.
- Parsing stays pure (`PlexParsing`, `HeroText`) and unit-tested with JSON samples.
- UI changes: re-record the README screenshots (see the `update-screenshots` skill).

**Docs**
- Keep README.md short and for end users; put technical detail in docs/DESIGN.md.
- Don't name a specific TV model in docs: the app targets any Android TV / Google TV.
