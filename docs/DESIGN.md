# TV Home — design

## Goals

- A clean, fast home screen for a 2 GB Android TV box: no ads, no third-party recommendations.
- Plex first: what you're watching and what's new, straight from your own server.
- Safe with credentials: no passwords or tokens typed, shown, logged, or committed.
- Easy to undo: the stock launcher is disabled, never removed.

## Architecture

```
MainActivity (HOME intent filter)
 └─ HomeViewModel ── state ──> HomeScreen / SignInScreen  (Compose for TV)
      ├─ AppRepository        installed TV apps (LEANBACK_LAUNCHER)
      ├─ PlexAccount          plex.tv: PIN sign-in, server discovery
      ├─ PlexServerApi        your server: onDeck, recentlyAdded, poster URLs
      ├─ TokenStore           Keystore-encrypted secrets
      └─ Http                 shared OkHttp client + PlexAuthInterceptor
```

| Code | Role |
|---|---|
| `MainActivity` | Registered as `HOME`. Back does nothing on the home screen. |
| `HomeViewModel` | Loads apps on every resume; refreshes Plex at most every 2 minutes. |
| `apps/AppRepository` | Lists apps with a TV launcher entry, with their 16:9 banners. |
| `plex/PlexClient` | `PlexAccount` (plex.tv) and `PlexServerApi` (your server). |
| `plex/PlexParsing` | Pure JSON parsing, unit-tested. |
| `plex/PlexIntents` | Opens a title in the Plex app, or falls back to opening Plex. |
| `security/TokenStore` | AES-256-GCM, key in the Android Keystore. |
| `net/Http` | One HTTP client; adds the Plex token as a header, only to your server. |

Each home-screen row has one data source. Adding a YouTube row later means
adding one more source and one more row, without changing the rest.

## Plex sign-in (plex.tv/link)

1. The box asks `plex.tv/api/v2/pins` for a 4-character code and shows it.
2. You open **plex.tv/link** on your phone, sign in there and enter the code.
3. The box polls the PIN every 2 s (for up to 10 minutes) and receives the account token.
4. It asks `plex.tv/api/v2/resources` for your servers. It picks the one you own, and uses
   that server's own access token.
5. It tries the server's **HTTPS** connections, local first, and keeps the first that
   answers `/identity`.

The box never sees your Plex password, and you never see or copy the token.

## How tokens are protected

| Risk | Mitigation |
|---|---|
| Token copied off the box | Encrypted with an AES-256-GCM key stored in the Android Keystore; the key never leaves it. |
| Android backup leaks it | `android:allowBackup="false"`. |
| Sent in clear text on the network | `usesCleartextTraffic="false"`. Only HTTPS connections are used (`*.plex.direct` certificates). |
| Ends up in URLs, caches or logs | Sent only as an `X-Plex-Token` header, added by an interceptor. Poster URLs and cache keys contain no token. |
| Sent to the wrong host | The interceptor adds it only for HTTPS requests to the selected server's host. |
| Committed to git | Never in source; `.gitignore` excludes local config, keystores and `.env` files. |
| Token revoked or stolen | "Sign out of Plex" wipes it from the box. Revoke it at plex.tv → Authorized Devices. A 401 from the server also wipes it. |

The app asks only for the `INTERNET` permission.

## Known limitations / to verify on the box

- **Opening a specific title in Plex**: `PlexIntents` tries a `plex://` deep link. Plex doesn't
  document that format, so it needs testing. If it fails, selecting a poster opens Plex.
- **HTTPS on the local network** relies on `*.plex.direct` DNS. Some routers block it
  ("DNS rebinding protection"). In that case either allow `plex.direct` on the router, or
  the server is reached through its remote HTTPS address.
- **One server**: the first owned server is used. Choosing between several servers comes later.
- **No offline cache** of the rows yet. Posters are cached on disk (64 MB), but the lists are
  reloaded at each start.
- **Remote shortcut buttons** (YouTube, Prime Video, Apps) do nothing once the stock launcher
  is off. CleanYourTV solves this with an accessibility service; that's a candidate for a
  later iteration.

## Roadmap

1. **v0.1 (this)**: Home + Apps row + Plex sign-in + Continue Watching / Recently Added.
2. Test on the box; fix the Plex deep link; signed release build.
3. Offline cache of rows; server picker; per-library rows (Movies, TV Shows).
4. YouTube row (channel RSS feeds or YouTube subscriptions).
5. Remote button mapping.
