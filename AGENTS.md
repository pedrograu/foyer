# AGENTS.md

Foyer: an ad-free home screen for Android TV / Google TV, built around Plex. Kotlin + Jetpack
Compose for TV, minSdk 26. Users: [README.md](README.md). Architecture and security:
[docs/DESIGN.md](docs/DESIGN.md).

| Path | What |
|---|---|
| `app/src/main/java/io/github/pedrograu/foyer/` | The app: `plex/` (sign-in, API, parsing, images), `data/` (Room cache), `weather/`, `security/TokenStore.kt`, `net/Http.kt`, `ui/` |
| `app/src/test/` | Unit tests and Paparazzi screenshot tests |
| `tools/foyer.sh` | The only way to change a TV; tested by `tools/test/` against a fake TV |
| `PROMPT.md` | Install guide for agents on the user's computer |

## Commands

```bash
./gradlew testDebugUnitTest assembleDebug    # unit + screenshot tests
./gradlew assembleRelease                    # the build to install on a TV
tools/test/run.sh                            # foyer.sh against a fake TV
```

Needs JDK 17–21 and Android SDK 35 (`ANDROID_HOME` or `local.properties`).

## Rules

**Git**: trunk-based. Commit small, complete changes to `main` and push; run the relevant
tests first. No long-lived branches; hide unfinished features behind a switch.

**Security**
- Never log, print, display, commit or put in a URL a Plex token. Tokens live only in
  `TokenStore` and reach the server only as an `X-Plex-Token` header from
  `PlexAuthInterceptor`, over HTTPS, to the selected server's host.
- Image URLs (`PlexImages`) stay token-free: they are cache keys and get stored.
- Never ask for the Plex password or token. Sign-in is the plex.tv/link code flow.
- Keep `allowBackup="false"` and `usesCleartextTraffic="false"`.

**Changing a TV**
- Only through `tools/foyer.sh`. Never run `pm disable-user`, `pm enable`, `pm uninstall` or
  `cmd role` by hand: the script saves the original state and enforces the safe order
  (setup wizard before the launcher; rollback launcher first).
- Foyer's own Home screen setup (`setup/`) uses the TV's adb for the steps of `install` and
  `home` only, each only if missing. It never disables or removes a package; `lock` stays in
  `foyer.sh`.
- Never delete `~/.foyer/` or the TV's `/data/local/tmp/foyer.state`: rollback depends on them.
- Ask the user before each `install`, `home`, `lock` or `rollback`.
- Changing `foyer.sh`? Add a case to `tools/test/run.sh` (and `fake-adb.sh` if needed).

**Code**
- Self-explaining code; comment only what it can't say (a platform quirk, a safety order).
- Data flows server → Room → screen. A new row type gets a source, a name in `data/Rows` and
  a row in `HomeScreen`.
- Target 1–2 GB devices: decode images at fixed small sizes (`PlexImages.CARD_*`,
  `BACKDROP_*`), prefetch to disk, keep the memory cache small.
- Keep parsing pure and unit-tested with JSON samples.
- After UI changes, re-capture the README and landing-page screenshots from a real TV
  (`update-screenshots` skill).

**Docs**: README short and for end users; technical detail in docs/DESIGN.md. Don't name a
specific TV model.
