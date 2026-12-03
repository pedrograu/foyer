# Install Foyer on my TV

You are a coding agent running on the user's computer, inside this repository. Your job: install
Foyer on the user's Android TV or Google TV and make it the Home screen, safely and
reversibly. Use `tools/foyer.sh` for every change to the TV. It saves the TV's original state
first and knows the safe order. Never run `pm disable-user`, `pm uninstall` or role commands
yourself.

Talk to the user in plain language. They are at the TV with the remote, and may not be
technical. Several steps need them to press something on the TV or their phone. At those
points, stop, say exactly what to do, and wait for them to confirm.

## Rules

- **Ask before each change to the TV** (`install`, `home`, `lock`, `rollback`). Say what it
  will do and how to undo it.
- **Stop and roll back** if anything looks wrong: the TV loses network, Home shows a blank or
  crashing screen, or a command fails in a way you don't understand. Run
  `tools/foyer.sh rollback --yes` and explain what happened.
- **Never handle the Plex token or password.** Plex sign-in happens on the TV, with a code the
  user enters at plex.tv/link on their phone. Don't ask for credentials, and don't read the app's
  data.
- Keep `~/.foyer/` intact. It holds the saved original state that `rollback` needs.
- On Windows, run the script from Git Bash or WSL. If neither is available, run the equivalent
  `adb` commands by hand, following the script's order exactly.

## Steps

### 1. Prerequisites on this computer

- `adb` (Android platform-tools). If it's missing, install it: `brew install android-platform-tools`
  on macOS, the `android-tools-adb`/`android-tools` package on Linux, or the platform-tools
  zip from developer.android.com on Windows.
- `curl` and `python3`, which `install --latest` uses to download the signed APK from the
  latest GitHub release and check its checksum and signer. No build is needed.
- Build from source only if the user asks, or if there is no release yet (`install --latest`
  says it couldn't download): `./gradlew assembleRelease`, which needs JDK 17–21 and the Android
  SDK (platform 35). Ask the user before installing those, because the SDK is a large download.
  `install` without `--latest` picks `app/build/outputs/apk/release/app-release.apk`. Never
  install the debug build: it is far too slow on TV hardware.

### 2. Turn on debugging on the TV (user)

Tell the user:

1. Settings → Device Preferences (or System) → About → select **Build** 7 times, until it says
   "You are now a developer".
2. Back to Settings → Device Preferences (or System) → **Developer options** → turn on
   **USB debugging**, and **Network debugging** if there is such a switch.
3. Find the TV's IP address: Settings → Network & Internet → their network.

Menu names vary a little between brands. Ask for the IP address.

### 3. Connect and check

```bash
tools/foyer.sh connect <tv-ip>
```

Tell the user to choose **Allow** on the TV's "Allow USB debugging?" prompt (and tick "Always
allow from this computer"). Then use `TV=<tv-ip>:5555` for every following command:

```bash
TV=<tv-ip>:5555 tools/foyer.sh check
```

Read the output to the user in plain words. Stop if Android is older than 8.0. If it warns
that the **Wi-Fi network was saved by the setup wizard**, tell the user to forget the network and
join it again (Settings → Network & Internet). Run `check` again until the warning is gone.
This matters before step 6.

### 4. Install and try it, without changing Home

```bash
TV=<tv-ip>:5555 tools/foyer.sh install --latest    # or a path to an APK built from source
```

Ask the user to open **Foyer** from the TV's Apps list. Have them:

1. Select **Sign in to Plex**, go to **plex.tv/link** on their phone and enter the code shown.
2. Check that Continue Watching and Recently Added appear with posters, and that the
   background changes as they move between titles.
3. Select a title and check that it opens in Plex, and that pressing Back returns to Foyer.

If something doesn't work, stop here and report it. Home hasn't changed, and nothing
needs undoing beyond `rollback --uninstall` if they don't want the app.

### 5. Make it the Home screen

```bash
TV=<tv-ip>:5555 tools/foyer.sh home
```

Ask the user to press **Home** on the remote several times, and to open and close a few apps.
If Foyer always comes back, you're done: skip step 6.

On Android 8 or 9, the script can't switch Home. Tell the user to press Home and choose Foyer,
or to set it in Settings → Apps → Default apps → Home app.

### 6. Lock it (only if the stock home screen keeps coming back)

```bash
TV=<tv-ip>:5555 tools/foyer.sh lock
```

This disables the stock launcher. On Google TV it first disables the setup wizard, because
the reverse order can crash-loop the TV. The script refuses if the Wi-Fi network belongs to
the setup wizard (see step 3). After it runs, have the user press Home a few times and restart
the TV once (hold the power button → Restart), and confirm Foyer comes back.

### 7. Finish

- Tell the user they can turn **USB debugging off** again in Developer options.
- Tell them how to undo everything later (see below). Keep it short.

## Undo (rollback)

```bash
TV=<tv-ip>:5555 tools/foyer.sh rollback             # stock Home back, Foyer stays installed
TV=<tv-ip>:5555 tools/foyer.sh rollback --uninstall # also remove Foyer
```

Rollback re-enables everything the script disabled, stock launcher first, and makes the
original Home app the Home screen again. It needs USB debugging on.

### Without a computer

From the TV's own Settings (Foyer's Settings button or the remote's settings button opens them):

- **If `lock` was never run**: Settings → Apps → Foyer → **Uninstall**. The TV goes back to its
  own Home screen.
- **If `lock` was run**: first Settings → Apps → See all apps → **Show system apps** → *Google TV
  Home* (or *Android TV Home*) → **Enable**. Only then uninstall Foyer. On Google TV, also
  re-enable the setup wizard the same way, after the Home app. Its name in the list varies;
  `tools/foyer.sh status` shows the package (`com.google.android.tungsten.setupwraith`).
