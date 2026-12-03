# Foyer — design

## Goals

- A clean, fast home screen for Android TV / Google TV devices, including low-RAM ones (1–2 GB):
  no ads, no third-party recommendations.
- Plex first: what you're watching and what's new, straight from your own server.
- Safe with credentials: no passwords or tokens typed, shown, logged, or committed.
- Easy to undo: the stock launcher is disabled, never removed.

## Architecture

```
MainActivity (HOME intent filter)
 └─ HomeViewModel ── state ──> HomeScreen (hero + rows) / SignInScreen   (Compose for TV)
      ├─ AppRepository        installed TV apps (LEANBACK_LAUNCHER)
      ├─ PlexAccount          plex.tv: PIN sign-in, server discovery
      ├─ PlexServerApi        your server: onDeck, recentlyAdded
      ├─ PlexCacheDb (Room)   SQLite copy of the rows: the screen always draws from here
      ├─ PlexImages           token-free, server-resized card / backdrop URLs
      ├─ TokenStore           Keystore-encrypted secrets
      └─ Http                 shared OkHttp client + PlexAuthInterceptor
```

Data flow: **server → SQLite → screen**. A refresh writes each row to the database in one
transaction, and the screen observes the database. A slow or offline server never blanks
the home screen.

| Code | Role |
|---|---|
| `MainActivity` | Registered as `HOME`. Back does nothing on the home screen. |
| `HomeViewModel` | Loads apps on every resume; refreshes Plex at most every 2 minutes, and on every press of Home on the remote (there is no Refresh button); combines cached rows with the connection status. |
| `data/PlexCache` | Room database (`row_items` table): titles, summaries, image paths, progress. |
| `ui/HomeScreen` | Apps panel (weather, favourite apps, menu), top bar (first app, tabs, search, clock), hero area (backdrop + details), rows of wide cards, apps row. |
| `ui/HeroText` | Metadata line ("S2 · E4 … · TV-14 · 52m · ★ 8.4"), time left. |
| `apps/AppRepository` | Lists apps with a TV launcher entry, with their 16:9 banners. |
| `plex/PlexClient` | `PlexAccount` (plex.tv) and `PlexServerApi` (your server). |
| `plex/PlexParsing` | Pure JSON parsing, unit-tested. |
| `plex/PlexIntents` | Opens a title in the Plex app, or falls back to opening Plex. |
| `security/TokenStore` | AES-256-GCM, key in the Android Keystore. |
| `net/Http` | One HTTP client; adds the Plex token as a header, only to your server. |

Each home-screen row has one data source. Adding a YouTube row later means
adding one more source and one more row, without changing the rest.

## Hero area

- When a card gets focus, the top of the screen shows that title's **background art**
  (Plex `art`, or the show's art for episodes). It also shows the title, a metadata line, the
  time left and 3 lines of summary.
- The title is the show's or movie's **logo** (Plex `clearLogo`, fetched as PNG to keep its
  transparency) when there is one, otherwise the name in spaced capitals. Episodes and
  seasons don't carry their show's logo, so each refresh reads the details of every show in
  the rows (`/library/metadata/<show>`, one small request per show, in parallel); a failed
  lookup just means the text title.
- The **screen colours follow the art**: a tiny copy of the background (about 32×18 px,
  from the disk cache) gives the main hue (`ArtColors`, pure and unit-tested). The page
  background and the progress bars fade to it over 600 ms. The colours are read only while
  drawing, so the fade repaints without recomposing the rows.
- The art is darkened towards the left and bottom with gradients, so text and rows stay
  readable on any image. It is not blurred: a real-time blur is expensive on this hardware.
- The background only changes once focus has **rested 250 ms** on a title, so holding an
  arrow key doesn't load an image per card. Changes cross-fade over 450 ms.
- Moving onto the Apps row fades back to the plain background and colours.
- **Favourite apps** are the user's choice (`TopBarApps`, pure and unit-tested): an ordered
  list of package names in SharedPreferences. They live in the apps panel (below), which has 6
  places; free ones show a **+** that opens a picker of the apps not yet in it. Until changed it
  shows the first 6 apps; uninstalled apps drop out. The first one also sits at the left of
  the top bar. Holding OK on an app enters **edit mode** on its panel icon (adding it first if
  needed, and opening the panel): Left/Right move it, Down removes it, OK or Back finish.
  There is deliberately no pop-up menu: the release of the long press would land on its first
  entry. In edit mode an OK release only counts after an OK press made in edit mode.
- The focused row scrolls to the top of the list, so rows replace each other under the hero
  instead of leaving part of the previous row showing.
- Cards are 16:9. Continue Watching shows each show's art; Recently Added shows each new
  episode's own still, so several episodes of one show don't look the same.
- Where a card shows art, it is **another background than the hero's** when the title has one,
  so the card doesn't repeat the picture behind it. Each refresh reads `/arts` once for each
  title (the show's, for episodes) that has no saved one; the find is saved in SQLite next to
  the main background's path, which changes when that background is replaced. Titles with a
  single background keep it on their cards too. TheTVDB backgrounds are preferred: its rules
  keep text off them, while TMDB's can be promo art with the title on it (Plex's `/arts` doesn't
  say which), so a movie card may still show its title in the picture.

## Apps panel and the vertical stack

- The screen is a **stack of three layers**, top to bottom: the weather screen, the apps panel
  (about a third of the screen: the weather now and the next four days, the favourite apps
  with their names, and ☰), and the home screen. Only one is in focus. **Up** from the top
  bar brings the panel down; Up from the panel's weather brings the weather screen down.
  **Down** or **Back** goes the other way, and focus returns to where it came from.
- The layers **move together**: the panel pushes the whole home screen down by its height,
  and the weather screen pushes both down by a screen. It is one animated value (0, 1 or 2;
  320 ms for the panel, 450 ms for the weather) applied as a `graphicsLayer` translation, so
  nothing is laid out again during the slide. The home screen dims slightly while pushed down.
- The **Home button** opens Foyer with the panel down and the first app focused: Home then OK
  opens it. (`MainActivity` counts Home presses in `HomeState.homePresses`; a cold start from
  Home counts as one.) Coming back from an app with Back leaves the panel closed. Apps that
  arrive a moment after Home (at start-up) still get focus, until a key is pressed.
- Focus stays in the open layer: the home screen's focus group refuses entry while the panel
  is open, and the panel and weather screen refuse exit while open. The refusals stop as soon
  as a layer starts closing, or moving focus back by code would fail and focus would be lost.
- Closing the panel after Home focuses the card the hero shows (always on screen), not a
  row's first card, which may be scrolled away.

## Library tabs

- The top bar has **Home** plus one pill per Plex **movie or TV library** the account can see,
  named and ordered as on the server (music and photo libraries are left out). The pills
  scroll sideways if they don't fit. **Menu → Foyer settings → Libraries** lists every such library with a
  check box to hide or show its tab (saved on the device). Back on a library tab returns to
  Home. A tab opens as soon as focus rests on its pill for 250 ms (no OK needed), so tabs can
  be flipped through; sliding past pills doesn't load each library. Down enters the tab.
- A tab shows the library's newest titles as a row of wide cards, then the whole library as
  an A–Z poster grid (7 columns), with a letter strip on the right ("#", A–Z; letters with no
  titles are dimmed and skipped). Holding Up or Down shows the current letter in large type.
- Data flows like the rows. Each normal refresh reads `/library/sections` (one small request)
  and keeps the list in preferences. Opening a tab fetches that library
  (`/library/sections/<id>/all`, 100 titles per request) if it is older than 30 minutes,
  sorts it A–Z (`LibraryIndex`: Plex's sort title, accents and case ignored, digits first) and
  saves it in Room as a row named `library:<id>`. The screen observes Room. Libraries that
  disappear from the server are deleted from the cache.
- Some servers answer **500** for a page containing a title they can't send. `Paging` then
  retries that page in smaller pieces down to single titles and skips only a title that still
  fails (giving up after 10 in a row), so one bad title doesn't hide a whole library.
- Posters (220×330) load only as they scroll into view and are not pre-downloaded, since a
  library can hold thousands of titles; the disk cache keeps the ones already seen.

## Show pages

- Selecting a **show** (in a library tab) or a **season** (in Recently Added) opens its page
  over the current tab; movies and episodes play straight away. Back closes the page and puts
  focus back on the title that opened it (library tabs keep their scroll position).
- The page shows the show's art, logo, details and summary, a **Resume / Play S2 · E5**
  button for the next episode (Plex's "on deck" for the show, from
  `/library/metadata/<show>?includeOnDeck=1`; the season's first episode if there is none),
  season pills that open as soon as focus rests on them, and the open season's episodes
  (still, number, title, length, progress, a tick when watched). It opens on the season asked
  for, else the next episode's season, else the first season after "Specials".
- Data flows like everything else: the show, its next episode, its seasons
  (`/library/metadata/<show>/children`) and each season's episodes (`…/<season>/children`)
  are saved in Room as rows `show:`, `ondeck:`, `seasons:` and `episodes:` plus the key, and
  the page observes them. A show seen before appears at once while fresh data loads.
- A whole show can't be sent to Plex's `plex://watch/video` link (Plex just opens its home
  screen), which is why shows get their own page.

## Search, title menu, inputs

- **Search** (🔍 before the tabs) opens a text box; the TV's keyboard types into it and results
  follow as you type, 400 ms after the last key (`/hubs/search`, movies and shows hubs only,
  `PlexParsing.searchResults`). Back closes it.
- **Holding OK on a title** opens a small menu: play from the beginning (titles in progress),
  play or resume, mark watched or unwatched (`/:/scrobble` and `/:/unscrobble`; for a show or
  season, every episode), go to the show (episodes and seasons). A menu opened by holding OK
  ignores OK until it is pressed again inside it, so the release can't pick an entry.
- **Inputs** (☰ → Inputs) lists the TV's pass-through inputs (`TvInputManager`, HDMI and
  similar) and switches with a `TvContract` pass-through URI, which the system TV app opens.
  Boxes without inputs (most streaming boxes) don't show the entry.
- Wide cards show the title's **logo** when it has one, decoded small (240×68 px) from the
  same file as the hero's.

## Weather

- The apps panel shows the weather now and the next four days: drawn icons (`ui/WeatherIcon.kt`: clear, partly
  cloudy, cloudy, fog, rain, snow, storm, by day or night) and temperatures, in °F in the
  countries that use it, otherwise °C. It comes from [Open-Meteo](https://open-meteo.com)
  (`weather/Weather.kt`): free, no account or key, over HTTPS.
- **Where**: Foyer settings → Weather lets you type a city (Open-Meteo's place search) and pick
  it. Until then, or after choosing "Automatic", the place is guessed once from the TV's
  internet address by [ipapi.co](https://ipapi.co) and saved. Android TVs rarely have a location
  service, and a location permission would be one more thing to grant.
- **What each service gets**: ipapi.co sees the TV's internet address (that is what it
  locates); Open-Meteo gets the place's coordinates, rounded to about 100 m, or the typed city
  name. No Plex token or account detail goes to either: `PlexAuthInterceptor` only adds the
  token for the Plex server's host.
- **Weather screen** (`ui/WeatherScreen.kt`): Up from the panel's weather (or OK on it)
  brings it down as the top layer of the stack (see Apps panel); Down or Back returns. A strip of the next 7 days
  sits at the bottom; the day in focus fills the screen above: a large animated icon, the
  temperature (today: now, feels like, high and low; other days: high / low), up to six
  details (rain chance and amount, wind, humidity, UV index, sunrise, sunset) and an
  hour-by-hour chart: a smooth temperature curve, the chance of rain as bars (bright when rain
  is actually forecast), and the sky every 3 hours. On today, hours already gone are faded and
  a line marks now. Each day card has a bar placing its low–high within the week's range.
- **Moving between days**: the headline slides in from the side it was reached from, the chart
  morphs from the old day's shape into the new one's, and the background's sky gradient fades
  to the new day's weather. The background also has a slow ambient layer: rain streaks, snow,
  drifting fog or cloud, a glow of sun, stars on a clear night, flashes in a storm. It is one
  `Canvas` with a fixed set of particles, and it's drawn only while the screen is open.
- **Data**: all of it comes in the same Open-Meteo request (`current`, `daily`, and `hourly` for
  all 7 days from midnight today), so the screen opens at once and offline. Wind is in mph
  where °F is used, else km/h. `WeatherNow.fromToday` drops the days already past but keeps
  every hour of today. It is given the time rather than reading the clock, so its tests don't
  depend on the date. Readings saved by an older Foyer lack the new fields (they're nullable)
  and only show what they have, until the next refresh.
- **Animated icons only in the weather screen**: rain falls, snow drifts, rays turn, clouds drift, lightning
  flashes, in a 2.4 s loop that matches at both ends. The icon by the clock stays still: a
  moving icon on the home screen would pull the eye from the artwork and redraw the screen
  continuously on weak TVs.
- Read when Foyer starts and at most every 30 minutes after (on resume). The place and the
  last reading are saved in preferences, so the weather shows at once on the next start; a
  reading older than 3 hours isn't shown. Failures keep the last reading and show nothing
  else: the weather is a nicety, never an error on screen.

## Performance on TV hardware

- Install the **release** build (`./gradlew assembleRelease`; `foyer.sh install` picks it).
  The debug build runs Compose several times slower, which on a low-end TV means seconds
  per key press. The release build is signed with the release key when
  `foyer.releaseStoreFile` and its password are set up (see `app/build.gradle.kts`), else with
  the debug key. Builds signed with different keys can't install over each other: switching
  means uninstalling, which loses the Plex sign-in.
- The hero background (picture plus two gradients) is drawn into its own cached layer
  (`CompositingStrategy.Offscreen`), so focus animations don't redraw a full-screen picture
  each frame; the window's own background is removed because the screen paints its own.
  On a 2 GB Google TV this halved GPU time per frame.
- Testing tip: on some TVs `adb screencap` stalls the GPU for about 5 s, and remote presses
  sent meanwhile are lost or late. Wait a few seconds after a capture before pressing keys.

## Caching and memory (low-RAM devices)

The scarce resource is RAM, not storage, so the app keeps a lot on disk and little in memory.

| What | Where | Size |
|---|---|---|
| Row contents (titles, summaries, image paths, progress) | SQLite via Room, app-private storage | a few hundred KB |
| Cards, backgrounds and logos (raw image bytes) | Coil disk cache, app-private cache dir | up to 200 MB |
| Decoded images on screen | Coil memory cache | ≤ 15% of the app's heap |

- After each refresh, every card (352×198), background (1920×1080) and logo (fitted in
  840×240) in the rows is
  **pre-downloaded to disk** (memory cache bypassed). Focus changes then decode from flash,
  with no network wait.
- Images are resized **by the Plex server** (`/photo/:/transcode`), so the TV never
  downloads or decodes full-size artwork. Backgrounds are fetched at 1080p, the size
  Android TV draws apps at: smaller looks soft when stretched, larger is wasted. That is
  about 8 MB decoded; the memory-cache cap above bounds how many are kept.
- At start-up the image interceptor is authorized from the cached server address, so cached
  cards and backgrounds show before the first refresh finishes.
- The database is a cache: on a schema change it is rebuilt from the server
  (`fallbackToDestructiveMigration`).
- Nothing is kept forever. Home and library rows are replaced whole on each refresh, and a
  library that leaves the server takes its rows with it. Show pages are only refreshed when
  opened, so each refresh also forgets those whose show is no longer in any TV library, or
  that haven't been opened for 30 days (`ShowPageCleanup`, pure and unit-tested). A show
  counts as gone only if the libraries were fetched after its page was saved, and the open
  page is never forgotten.

## Plex sign-in (plex.tv/link)

1. The box asks `plex.tv/api/v2/pins` for a 4-character code and shows it.
2. You open **plex.tv/link** on your phone, sign in there and enter the code.
3. The box polls the PIN every 2 s (for up to 10 minutes) and receives the account token.
4. It asks `plex.tv/api/v2/resources` for your servers. It picks the one you own, and uses
   that server's own access token. Menu → Foyer settings → Plex server lists the others,
   including servers friends share with you (`owned=false`, each with its own access token
   for you). Switching connects to the new server first, then clears the cached rows,
   libraries and images of the old one.
5. It tries the server's **HTTPS** connections, local first, and keeps the first that
   answers `/identity`.

The box never sees your Plex password, and you never see or copy the token.

## How tokens are protected

| Risk | Mitigation |
|---|---|
| Token copied off the device | Encrypted with an AES-256-GCM key stored in the Android Keystore; the key never leaves it. |
| Android backup leaks it | `android:allowBackup="false"`. |
| Sent in clear text on the network | `usesCleartextTraffic="false"`. Only HTTPS connections are used (`*.plex.direct` certificates). |
| Ends up in URLs, caches or logs | Sent only as an `X-Plex-Token` header, added by an interceptor. Poster URLs and cache keys contain no token. |
| Sent to the wrong host | The interceptor adds it only for HTTPS requests to the selected server's host. |
| Committed to git | Never in source; `.gitignore` excludes local config, keystores and `.env` files. |
| Token revoked or stolen | "Sign out of Plex" (Menu → Foyer settings, after a confirmation) wipes it from the device. Revoke it at plex.tv → Authorized Devices. A 401 from the server also wipes it. |
| Cache reveals what you watch | The cache holds no tokens and no full URLs, lives in app-private storage, and is excluded from backups. Sign-out (or a 401) deletes the database and both image caches. |

The app asks only for the `INTERNET` permission.

## Known limitations / to verify on a device

- **Opening a specific title in Plex**: Plex doesn't document its links. `PlexIntents` uses
  `plex://watch/video?uri=server://<machineId>/com.plexapp.plugins.library/library/metadata/<key>`,
  the form the Plex app (2026.22) itself handles, plus `&offset=<seconds>` to resume a
  title in progress (Plex's own Continue Watching links use `offset`). Checked on a Google
  TV: episodes and movies play directly and resume where they were left. The earlier
  `plex://server://…` form only opened Plex. Plex accepts any `plex://` link, so if the
  form changes, selecting a card just opens Plex. Not yet checked: what happens for a
  whole season (Recently Added can list seasons).
- **HTTPS on the local network** relies on `*.plex.direct` DNS. Some routers block it
  ("DNS rebinding protection"). In that case either allow `plex.direct` on the router, or
  the server is reached through its remote HTTPS address.
- **One server**: the first owned server is used. Choosing between several servers comes later.
- **Selecting a card before Foyer is online** (just after the TV starts, or while the server
  is unreachable): the rows may be from before the server last changed (a re-scanned title
  gets a new key), and the network or server may not be up yet. Plex then fails with "failed
  to fetch play queue" and, on retry, "item not known". So until a refresh has succeeded,
  `HomeViewModel.play` first asks the server for the title (`/library/metadata/<key>`). It
  opens the title in Plex only if the server has it, using the server's current details
  (resume point included), and starts a refresh. If the server can't be reached or no longer
  has the title, Foyer says so and doesn't open Plex. "Connecting…" shows only when the
  check takes over 0.7 s. Once online, cards open in Plex right away, with no extra
  request.
- **Plex drops a title it is started with.** When Plex isn't running (often: TVs free its
  memory), the link that starts it arrives before Plex has connected to the server, which
  takes it 5–8 s. Plex shows a black screen, then "failed to fetch play queue", and ignores
  the same link sent again. It happens with any title, and the server is fine: started
  normally and given the link a few seconds later, Plex plays. Foyer can't see whether Plex
  is running (no other app's processes are visible, and Plex has no local port), and the
  server lists a new playback too late to help. What it can see is **audio focus**: a player
  asks for it about a second after it accepts a title. So `openAndMakeSurePlexPlays` holds
  audio focus while handing the title over. If no player takes it within 8 s, Foyer reopens
  Plex on a fresh home screen (`PlexIntents.restartPlex`), waits 2.5 s and sends the title
  again, at most twice. Coming back to Foyer cancels this. Android blocks opening screens from
  the background, so this needs "Display over other apps" (`SYSTEM_ALERT_WINDOW`).
  `foyer.sh install` grants it with `appops`, and `rollback` resets it. Without it, Foyer
  behaves as before.
- **Why `lock` disables the stock launcher**: holding Android's Home role isn't enough on TVs.
  Tested on Android TV 11 (December 2026): Foyer asked for the role itself
  (`RoleManager.createRequestRoleIntent`), Android granted it, and Home still opened the stock
  launcher, whose Home intent filter has a higher priority (2) than an ordinary app can declare.
  Without a computer, the only other ways are an accessibility service that catches the Home
  button, or adb over the TV's own wireless debugging.
- **Remote shortcut buttons** (YouTube, Prime Video, Apps) do nothing once the stock launcher
  is off. CleanYourTV solves this with an accessibility service; that's a candidate for a
  later iteration.

## Roadmap

1. **v0.1**: Home + Apps row + Plex sign-in + Continue Watching / Recently Added.
2. **v0.2 (this)**: hero area with background art; SQLite cache; images pre-downloaded to disk;
   screenshots.
3. Test on real devices; fix the Plex deep link; signed release build.
4. Server picker; per-library rows (Movies, TV Shows).
5. YouTube row (channel RSS feeds or YouTube subscriptions).
6. Remote button mapping.
