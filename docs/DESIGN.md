# Foyer — design

## Goals

- A clean, fast home screen for Android TV / Google TV, including low-RAM devices (1–2 GB).
- Plex first: what you're watching and what's new, from your own server.
- Safe with credentials: no password or token typed, shown, logged or committed.
- Easy to undo: the stock launcher is disabled, never removed.

## Architecture

```
MainActivity (HOME intent filter)
 └─ HomeViewModel ── state ──> HomeScreen / SignInScreen   (Compose for TV)
      ├─ AppRepository        installed TV apps (LEANBACK_LAUNCHER)
      ├─ PlexAccount          plex.tv: PIN sign-in, server discovery
      ├─ PlexServerApi        your server: rows, libraries, shows, search
      ├─ PlexCacheDb (Room)   SQLite copy of everything shown
      ├─ PlexImages           token-free, server-resized image URLs
      ├─ TokenStore           Keystore-encrypted secrets
      └─ Http                 shared OkHttp client + PlexAuthInterceptor
```

Data flows **server → SQLite → screen**. A refresh writes each row to Room in one transaction
and the screen observes Room, so a slow or offline server never blanks the home screen. Home
rows, library tabs (`library:<id>`) and show pages (`show:`, `ondeck:`, `seasons:`,
`episodes:`) all work this way. Each row has one source; a new row type is one more source
and one more row.

Plex refreshes at most every 2 minutes, and on every press of Home (there is no Refresh
button). Parsing (`PlexParsing`, `HeroText`, `ArtColors`, `LibraryIndex`, `TopBarApps`,
`ShowPageCleanup`) is pure and unit-tested.

## Screen decisions

- **Layers**: weather screen, apps panel, home screen, stacked vertically. Up and Down move
  between them as one animated `graphicsLayer` translation, so nothing is laid out again
  during the slide. Focus can't leave the open layer, but the guards lift as soon as a layer
  starts closing, or focus would be lost.
- **Home button** opens Foyer with the apps panel down and the first app focused, so Home then
  OK opens it.
- **Hero background** changes only after focus rests 250 ms on a title, so holding an arrow
  doesn't load an image per card. It is darkened with gradients, not blurred: real-time blur
  is too expensive on this hardware. Screen colours follow a 32×18 px copy of the art, read
  only while drawing, so the fade doesn't recompose the rows.
- **Logos**: episodes and seasons don't carry their show's `clearLogo`, so each refresh reads
  every show in the rows once (in parallel). Fetched as PNG to keep transparency.
- **Card art** differs from the hero's when the title has a second background (`/arts`).
  TheTVDB backgrounds are preferred: its rules keep text off them, while TMDB's can be promo
  art with the title on it, and Plex doesn't say which.
- **Long press of OK** (title menu, top-bar edit mode) ignores the OK release that follows,
  so it can't pick the first entry. Top-bar apps are edited in place, not through a menu, for
  the same reason.
- **Show pages** exist because Plex's `plex://watch/video` link can't take a whole show.
- **Libraries**: fetched when a tab opens if older than 30 minutes, 100 titles per request.
  Some servers answer 500 for a page with one bad title; `Paging` splits the page down to
  single titles and skips only the bad ones. Posters aren't prefetched: a library can hold
  thousands.
- **Inputs** use `TvInputManager` and a `TvContract` pass-through URI; boxes without inputs
  don't show the entry.

## Weather

- [Open-Meteo](https://open-meteo.com): free, no account or key, HTTPS. One request holds
  current, daily and hourly data for 7 days, so the weather screen opens at once and offline.
- The place is chosen in settings, or guessed once from the TV's internet address by
  [ipapi.co](https://ipapi.co): TVs rarely have a location service, and a permission would be
  one more thing to grant. Open-Meteo gets coordinates rounded to about 100 m. Neither gets
  anything about Plex.
- Read at start and at most every 30 minutes; a reading older than 3 hours isn't shown.
  Failures show nothing: the weather is a nicety, never an error.
- Icons animate only on the weather screen. On the home screen they would pull the eye from
  the artwork and redraw continuously on weak TVs.

## Performance and memory

RAM is scarce, storage isn't: keep a lot on disk and little in memory.

| What | Where | Size |
|---|---|---|
| Row contents | Room, app-private | a few hundred KB |
| Image bytes | Coil disk cache | up to 200 MB |
| Decoded images | Coil memory cache | ≤ 15% of the heap |

- Images are resized **by the Plex server** (`/photo/:/transcode`) to fixed sizes
  (`PlexImages.CARD_*`, `BACKDROP_*`). Backgrounds are 1080p, the size Android TV draws apps
  at.
- After each refresh, every card, background and logo in the rows is **pre-downloaded to
  disk**, so focus changes decode from flash with no network wait.
- The hero is drawn into its own cached layer (`CompositingStrategy.Offscreen`): on a 2 GB
  Google TV this halved GPU time per frame.
- Install the **release** build: the debug build is several times slower, seconds per key
  press on a low-end TV. Builds signed with different keys can't install over each other.
- The database is a cache: a schema change rebuilds it from the server. Show pages not opened
  for 30 days, or whose show is gone, are forgotten (`ShowPageCleanup`).
- Testing tip: on some TVs `adb screencap` stalls the GPU for about 5 s; wait before pressing
  keys.

## Plex sign-in (plex.tv/link)

1. Foyer gets a 4-character code from `plex.tv/api/v2/pins` and shows it.
2. You enter it at **plex.tv/link** on your phone; Foyer polls the PIN and receives the token.
3. `plex.tv/api/v2/resources` lists servers. Foyer picks the one you own and uses that
   server's own access token. Settings → Plex server lists the others, shared ones included;
   switching connects first, then clears the old server's cache.
4. It keeps the first of the server's **HTTPS** connections (local first) that answers
   `/identity`.

## How tokens are protected

| Risk | Mitigation |
|---|---|
| Copied off the device | AES-256-GCM, key in the Android Keystore. |
| Leaked by backup | `allowBackup="false"`. |
| Sent in clear text | `usesCleartextTraffic="false"`; HTTPS only (`*.plex.direct` certificates). |
| In URLs, caches or logs | Only an `X-Plex-Token` header, added by an interceptor. Image URLs and cache keys are token-free. |
| Sent to the wrong host | Added only to HTTPS requests to the selected server's host. |
| Committed to git | Never in source; `.gitignore` excludes local config, keystores and `.env`. |
| Revoked or stolen | Sign-out, or a 401 from the server, wipes it. Revoke at plex.tv → Authorized Devices. |
| Cache reveals what you watch | No tokens or full URLs, app-private, no backups. Sign-out deletes the database and image caches. |

The app asks only for `INTERNET`, plus two permissions granted by `foyer.sh` and taken back
by `rollback`: "Display over other apps" (see Known limitations) and "Install unknown apps",
for updates.

## Release signing

Every release is signed with the same key, and `foyer.sh install --latest` checks the
checksum and refuses an APK signed with any other (`RELEASE_CERT_SHA256` in `tools/foyer.sh`).
The Downloader code (4806552, an AFTVnews short link to `releases/latest/download/foyer.apk`)
skips that check on the first install; Android still refuses later updates signed with
another key.
To check a downloaded APK by hand, `apksigner verify --print-certs` should show this SHA-256
certificate fingerprint:

```
DB:A7:A2:B0:AE:8E:D0:33:63:20:AA:8A:EC:C9:D5:7D:5F:62:8A:26:08:4B:4E:9F:FC:B7:1D:99:25:51:C5:4E
```

## Updates from the app

- Once a day (and from Foyer settings → Check for updates) Foyer reads GitHub's latest
  release. If it is newer, Menu → Update Foyer appears.
- The APK URL is built from the version (`releases/download/v<x>/foyer-<x>.apk`), never taken
  from the API's answer. Before installing, Foyer checks the downloaded APK's package name,
  version, a higher `versionCode` and a single signer whose SHA-256 is the release
  certificate (`RELEASE_CERT_SHA256`, read from `foyer.sh` at build time). Anything else is
  deleted.
- Only a release-signed Foyer checks for updates; a debug or self-signed build couldn't
  install over itself anyway.
- Installed with `PackageInstaller`. Android shows a confirm screen the first time; from
  then on Foyer is the installer of record, and on Android 12+ updates install without one.
  Android stops Foyer to replace it and opens the new one as Home.

## What `foyer.sh` remembers

Before its first change to a TV, `foyer.sh` saves the original Home app, then every package
it disables, in order, to `~/.foyer/<serial>.state`. Each change also pushes the file to the
TV as `/data/local/tmp/foyer.state` (only adb's shell user can write there, and it holds
only package names), so `rollback` works from another computer or after `~/.foyer/` is lost.
On each run the two copies are merged: the original Home already saved here wins, and the
disabled lists are joined, since re-enabling a package that isn't disabled does nothing.
`rollback` deletes the TV's copy and keeps this computer's as `.rolled-back`.

## Home screen setup from the TV

Menu → Make Foyer the Home screen (shown while a step is missing; always in Foyer settings).

- Foyer connects to the TV's own adb at `127.0.0.1:5555`, which listens once USB or Network
  debugging is on. `setup/AdbClient` speaks the adb protocol: a fresh 2048-bit RSA key per
  run, kept only in memory, so the TV shows "Allow USB debugging?". Without "Always allow"
  nothing stays authorized.
- It runs only the missing steps of `foyer.sh install` and `home`: "Display over other apps",
  the Home role (Android 10+), and "Install unknown apps" last, because changing that one
  makes Android kill Foyer. A flag saved just before lets the restarted Foyer show the result.
- Never `lock`: disabling system apps needs the saved state and safe order of `foyer.sh`.
  On TVs whose stock launcher wins the Home intent anyway (see `lock` below), the result says
  so.
- Not supported yet: TVs with only "Wireless debugging" (TLS pairing). The setup reports it.

## Home button service (proposed, not built)

An optional accessibility service that opens Foyer when Home is pressed, for TVs where the
stock launcher keeps winning Home (see `lock` below) and `lock` is too risky or needs a
computer the user doesn't have.

Two ways to catch Home, which can be combined:
- **Key filter** (`flagRequestFilterKeyEvents`): the service sees `KEYCODE_HOME` before the
  system and opens Foyer instead. No flash. But Android then routes *every* key press
  through Foyer's process, volume and media keys included: if Foyer is busy or restarting,
  keys lag, and a bug can swallow them. Some TVs handle Home in firmware before
  accessibility sees it.
- **Window watch** (`TYPE_WINDOW_STATE_CHANGED`, limited with `packageNames` to the stock
  launchers): when the stock home appears, start Foyer. Works on every TV and never sees
  keys, but the stock home flashes for a moment each time.

For:
- Nothing is disabled: no setup-wizard order, no Wi-Fi risk, nothing for `rollback` to undo.
  Turning it off in Settings → Accessibility undoes it, even with no computer.
- Can be turned on from the TV: in Settings, or by Foyer's own adb (`settings put secure
  enabled_accessibility_services`), the same way as the Home setup.
- Could also fix the remote's shortcut buttons, which do nothing once the launcher is off.

Against:
- Android warns that the app can "observe your actions" and "control the device". That is a
  lot of trust to ask from a home screen, even with `canRetrieveWindowContent="false"`.
- Android 13+ "restricted settings" may block turning it on for Foyer installed by
  Downloader or a self-update (not by adb), and TV Settings may have no "Allow restricted
  settings" to clear it.
- Catching Home also catches long-press Home (Google TV's quick settings panel), unless it is
  passed through.
- Android unbinds a crashing service and some TVs forget it after an update; Home would then
  go back to the stock launcher with no warning.
- More code that only runs on real TVs, hard to test with Paparazzi or the fake TV.

Proposal: build only the window watch, off by default, offered by the Home setup only when
the Home role didn't take. Skip the key filter: a home screen that can make the volume keys
lag is worse than a flash. Keep `lock` as the clean option for those with a computer.

## Known limitations

- **Opening a title in Plex**: Plex doesn't document its links. `PlexIntents` uses
  `plex://watch/video?uri=server://<machineId>/com.plexapp.plugins.library/library/metadata/<key>&offset=<seconds>`,
  the form the Plex app handles itself. Checked on Google TV for movies and episodes; not yet
  for a whole season. If the form changes, a card just opens Plex.
- **Before Foyer is online** (just after boot, or with the server down), saved rows may hold
  stale keys and Plex fails with "failed to fetch play queue". So until a refresh succeeds,
  `HomeViewModel.play` first asks the server for the title and opens it only if it exists.
- **Plex drops a title it is started with**: when Plex isn't running, the link arrives before
  Plex has reached the server (5–8 s), and it shows "failed to fetch play queue". Foyer can't
  see whether Plex runs, but a player takes **audio focus** about a second after accepting a
  title. So Foyer holds audio focus while handing over; if no player takes it within 8 s, it
  restarts Plex, waits 2.5 s and sends the title again, at most twice. Opening Plex from the
  background needs "Display over other apps", which `foyer.sh install` grants and `rollback`
  resets.
- **HTTPS on the local network** relies on `*.plex.direct` DNS. A router with "DNS rebinding
  protection" blocks it; allow `plex.direct` there, or the remote address is used.
- **Why `lock` disables the stock launcher**: holding Android's Home role isn't enough on TVs.
  On Android TV 11, Foyer was granted the role and Home still opened the stock launcher, whose
  Home intent filter has a priority (2) no ordinary app can declare. Without a computer the only
  other way is an accessibility service catching Home.
- **No Play Store version**: a Play install couldn't become Home without adb anyway.
- **Android developer verification** (2027) exempts adb installs, and outside Play covers
  only phones and tablets for now. Recheck in 2027.
- **Remote shortcut buttons** (YouTube, Prime Video, Apps) do nothing once the stock launcher
  is off. An accessibility service could fix this later.
