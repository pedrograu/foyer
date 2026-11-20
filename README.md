# TV Home

A small, ad-free home screen (launcher) for Android TV / Google TV, built around Plex.
Developed for the **Xiaomi TV Box S (3rd gen), MiTV-AFMU0**, Android 14.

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

Status: **v0.2.** Builds and tests pass; not yet tested on the box.
YouTube rows are planned for a later iteration.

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

## Fast on a 2 GB box

- **SQLite cache (Room)**: the rows are saved on the box, so the home screen appears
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

## Install on the box

You need `adb` on a computer on the same Wi-Fi as the box, and **USB debugging** enabled on
the box (Ajustes → Preferencias del dispositivo → Información → press OK 7 times on
"Compilación", then Opciones para desarrolladores → Depuración por USB).

```bash
adb connect <box-ip>:5555          # accept the prompt on the TV
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

At this point TV Home is installed but **not yet your Home screen**: open it from the
Apps list to try it and sign in to Plex.

### Make it the Home screen

Follow the order from the [CleanYourTV guide for this box](https://github.com/Gathin23/cleanyourtv/blob/main/examples/xiaomi-mitv-afmu0/README.md).
The order matters: getting it wrong can make the box crash-loop.

1. **Check Wi-Fi ownership first** (`adb shell dumpsys wifi | grep -o 'cname=[^ ]*'`). If your
   network belongs to the setup wizard (`setupwraith`), forget it and re-join it in Settings.
2. Disable the setup wizard: `adb shell pm disable-user --user 0 com.google.android.tungsten.setupwraith`
3. Make TV Home the Home app:
   ```bash
   adb shell cmd role add-role-holder --user 0 android.app.role.HOME io.github.pedrograu.tvhome
   adb shell cmd role get-role-holders --user 0 android.app.role.HOME   # should print io.github.pedrograu.tvhome
   ```
4. Press Home on the remote and check TV Home appears.
5. Only then disable the stock launcher:
   `adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx`

### Restore the stock home screen

```bash
adb shell pm enable com.google.android.apps.tv.launcherx
adb shell cmd role add-role-holder --user 0 android.app.role.HOME com.google.android.apps.tv.launcherx
adb shell pm enable com.google.android.tungsten.setupwraith
```

Re-enable the stock launcher **before** the setup wizard. To remove TV Home completely:
`adb uninstall io.github.pedrograu.tvhome`.

When you're done, turn **USB debugging off** again.

## Signing out of Plex

"Sign out of Plex" on the home screen deletes the tokens, the cached rows and the cached
images from the box. To also revoke access on Plex's side, remove the "TV Home" device at
plex.tv → Account → Authorized Devices.
