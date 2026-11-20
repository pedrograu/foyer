# TV Home

A small, ad-free home screen (launcher) for Android TV / Google TV, built around Plex.
Developed for the **Xiaomi TV Box S (3rd gen), MiTV-AFMU0**, Android 14.

What it shows:

- **Continue Watching** and **Recently Added** from your Plex Media Server, with posters
- **Apps** row with every installed TV app (Plex first)
- Clock, date and a Settings button

No ads, no recommendations from Google, no tracking. It only talks to `plex.tv` (to sign in)
and to your own Plex server. See [docs/DESIGN.md](docs/DESIGN.md) for how it works and how
the Plex token is kept safe.

Status: **v0.1, first iteration.** Builds and unit tests pass; not yet tested on the box.
YouTube rows are planned for a later iteration.

## Build

Requirements: JDK 17–21, Android SDK with platform 35 (`ANDROID_HOME` set).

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

"Sign out of Plex" on the home screen deletes the tokens from the box. To also revoke them
on Plex's side, remove the "TV Home" device at plex.tv → Account → Authorized Devices.
