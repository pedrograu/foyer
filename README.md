# TV Home

A small, ad-free home screen (launcher) for Android TV and Google TV, built around Plex.

![Moving through Continue Watching and Recently Added: the background art and details cross-fade to each focused title, and fade out on the Apps row](docs/images/home.gif)

What it shows:

- **A hero area**: the focused title's background art, title, episode, age rating,
  length, rating, time left and summary. It cross-fades as you move around.
- **Continue Watching** and **Recently Added** from your Plex Media Server, with posters and
  progress bars
- **Apps** row with every installed TV app (Plex first)
- Clock, date and a Settings button

No ads, no recommendations from Google, no tracking. It only talks to `plex.tv` (to sign in)
and to your own Plex server. See [docs/DESIGN.md](docs/DESIGN.md) for how it works and how
the Plex token is kept safe.

Status: **v0.2.** Builds and tests pass; not yet tested on real hardware.
YouTube rows are planned for a later iteration.

## Requirements

|  | Minimum | Recommended |
|---|---|---|
| **Device** | Android TV or Google TV with a D-pad remote | Google TV |
| **Android version** | 8.0 (API 26) | 10 or newer: the Home app can be switched with one `adb` command |
| **RAM** | 1 GB | 2 GB or more |
| **Free storage** | 250 MB (app + image cache) | 500 MB |
| **Network** | Wi-Fi | Wired Ethernet or 5 GHz Wi-Fi |
| **Plex** | A Plex account and a Plex Media Server reachable over HTTPS | Server on the same home network, plus the Plex app on the TV to play titles |
| **Screen** | 720p | 1080p or 4K |

These are the levels the code is designed for (minSdk 26; images and caches sized for low-RAM
devices), not results from testing on hardware.

**About HTTPS:** TV Home only sends your Plex token over encrypted connections. Plex servers
provide them by default through `*.plex.direct` addresses. If your router blocks those
("DNS rebinding protection"), allow `plex.direct` in the router's settings.

## Screens

| | |
|---|---|
| ![Sign-in screen showing a 4-character code to enter at plex.tv/link](docs/images/sign-in.png) | ![Signed-out home screen with a "Sign in to Plex" button above the Apps row](docs/images/signed-out.png) |
| **Sign in** with a code at plex.tv/link: no password or token typed on the TV. | **Signed out**: apps still work; one button to connect Plex. |
| ![Home screen while the server is offline, with a red "Offline · showing saved rows" label](docs/images/home-offline.png) | |
| **Server off**: rows, posters and backgrounds come from the local cache. | |

The pictures and the animation are rendered from the app's real Compose code with
[Paparazzi](https://github.com/cashapp/paparazzi) (`ScreenshotTest`). The animation moves focus
the way the remote does. The titles and artwork in them are invented sample data.

To regenerate the animation:

```bash
./gradlew recordPaparazziDebug --tests '*ScreenshotTest.heroTransitions'
ffmpeg -i app/src/test/snapshots/videos/*heroTransitions_hero.png \
  -vf "fps=12,scale=800:-1:flags=lanczos,split[a][b];[a]palettegen=max_colors=192:stats_mode=diff[p];[b][p]paletteuse=dither=bayer:bayer_scale=4:diff_mode=rectangle" \
  -loop 0 docs/images/home.gif
```

## Fast on low-RAM devices

- **SQLite cache (Room)**: the rows are saved on the device, so the home screen appears
  instantly and still works when the server is off.
- **Images pre-downloaded to disk** (200 MB cache) after each refresh, so moving focus shows
  the background from local storage.
- **Small images in RAM**: posters are decoded at 300×450, backgrounds at 960×540, and
  the background only changes once focus rests on a title for 250 ms.

## Build

Requirements: JDK 17–21, Android SDK with platform 35 (`ANDROID_HOME` set, or `sdk.dir` in
`local.properties`).

```bash
./gradlew testDebugUnitTest assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk
```

## Install

You need `adb` on a computer on the same network as the TV, and **USB debugging** turned on:

1. Settings → Device Preferences (or System) → About: select **Build** 7 times, until it says
   you are a developer.
2. Settings → Device Preferences (or System) → **Developer options** → turn on **USB debugging**.
   Some devices also have a separate **Network debugging** switch; turn it on too.
3. Note the TV's IP address (Settings → Network & Internet → your network).

Menu names vary a little between manufacturers.

```bash
adb connect <tv-ip>:5555          # accept the prompt on the TV
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

At this point TV Home is installed but **not yet your Home screen**: open it from the
Apps list to try it and sign in to Plex.

### Make it the Home screen

First note which app is your Home screen now, so you can restore it later:

```bash
adb shell cmd role get-role-holders --user 0 android.app.role.HOME
```

Typical stock launchers:

| System | Stock launcher package |
|---|---|
| Google TV | `com.google.android.apps.tv.launcherx` |
| Android TV | `com.google.android.tvlauncher` |
| Others | whatever the command above prints |

**Android 10 and newer:**

```bash
adb shell cmd role add-role-holder --user 0 android.app.role.HOME io.github.pedrograu.tvhome
adb shell cmd role get-role-holders --user 0 android.app.role.HOME   # should print io.github.pedrograu.tvhome
```

**Android 8 and 9:** press Home on the remote and choose TV Home, or set it under
Settings → Apps → Default apps → Home app, if your device offers that.

Press Home and check that TV Home appears. Many devices, Google TV especially, keep sending
you back to the stock launcher. In that case you also have to disable the stock launcher
(`adb shell pm disable-user --user 0 <stock launcher package>`), and that step needs care:

- **Do it last**, only after TV Home works as Home.
- **On Google TV, check the setup wizard first.** If the stock launcher is disabled while the
  setup wizard (`com.google.android.tungsten.setupwraith`) is still enabled, the wizard can
  take over Home and crash-loop. The wizard may also own your saved Wi-Fi network.
  [CleanYourTV](https://github.com/Gathin23/cleanyourtv) documents the safe order, with lists
  for hundreds of models.

### Restore the stock home screen

```bash
adb shell pm enable <stock launcher package>
adb shell cmd role add-role-holder --user 0 android.app.role.HOME <stock launcher package>
```

If you disabled the Google TV setup wizard, re-enable it **after** the stock launcher:
`adb shell pm enable com.google.android.tungsten.setupwraith`.

To remove TV Home completely: `adb uninstall io.github.pedrograu.tvhome`.

When you're done, turn **USB debugging off** again.

## Signing out of Plex

"Sign out of Plex" on the home screen deletes the tokens, the cached rows and the cached
images from the device. To also revoke access on Plex's side, remove the "TV Home" device at
plex.tv → Account → Authorized Devices.
