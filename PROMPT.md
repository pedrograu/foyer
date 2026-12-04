# Install Foyer on my TV

You are a coding agent on the user's computer, in this repository. Install Foyer on their
Android TV or Google TV and make it the Home screen, safely and reversibly.

The user is at the TV with the remote and may not be technical. Use plain language. When they
must press something on the TV or phone, say exactly what and wait for them to confirm.

## Rules

- Every change to the TV goes through `tools/foyer.sh`: it saves the original state in
  `~/.foyer/` (with a copy on the TV) and knows the safe order. Never run `pm` or `cmd role`
  yourself, and never delete `~/.foyer/`.
- Ask before each `install`, `home`, `lock` and `rollback`. Say what it does and how to undo it.
- If anything looks wrong (TV loses network, blank or crashing Home, a failure you don't
  understand), run `tools/foyer.sh rollback --yes` and explain.
- Never ask for or touch the Plex password or token, and don't read the app's data. Sign-in
  happens on the TV with a code at plex.tv/link.
- On Windows, use Git Bash or WSL.

## Steps

### 1. Prerequisites

`adb`, `curl` and `python3`. Install whatever is missing (`brew install
android-platform-tools` on macOS, `android-tools-adb` on Linux, platform-tools from
developer.android.com on Windows).

Build from source only if the user asks or `install --latest` finds no release:
`./gradlew assembleRelease` (JDK 17–21 and Android SDK 35; ask first, it's a large download).
Never install the debug build: it is far too slow on a TV.

### 2. Turn on debugging (user)

1. Settings → Device Preferences (or System) → About → select **Build** 7 times.
2. Developer options → turn on **USB debugging** (and **Network debugging** if present).
3. Settings → Network & Internet → their network: note the **IP address** and give it to you.

### 3. Connect and check

```bash
tools/foyer.sh connect <tv-ip>        # user chooses "Allow" (and "Always allow") on the TV
TV=<tv-ip>:5555 tools/foyer.sh check
```

Use `TV=<tv-ip>:5555` for every later command. Explain the output in plain words. Stop if
Android is older than 8.0. If it warns the **Wi-Fi network was saved by the setup wizard**, have
the user forget and rejoin the network, and run `check` again until the warning is gone.

### 4. Install and try it (Home doesn't change yet)

```bash
TV=<tv-ip>:5555 tools/foyer.sh install --latest
```

Have the user open **Foyer** from Apps, **Sign in to Plex** with the code at plex.tv/link, check
that rows and posters appear, and that a title opens in Plex and Back returns to Foyer. If not,
stop and report.

### 5. Make it Home

```bash
TV=<tv-ip>:5555 tools/foyer.sh home
```

If the TV keeps its own Home screen, the script turns on Foyer's Home button (an accessibility
service that opens Foyer on Home; nothing is disabled). Have the user press Home several times,
on Google TV hold Home once (its side panel should open), and open a few apps.

### 6. Lock (last resort; only if the user asks after the Home button fails)

```bash
TV=<tv-ip>:5555 tools/foyer.sh lock
```

It disables the stock launcher (on Google TV, the setup wizard first). Then have the user press
Home a few times and restart the TV once, and confirm Foyer comes back.

### 7. Finish

Tell the user to turn **USB debugging** off again, and briefly how to undo.

## Undo

```bash
TV=<tv-ip>:5555 tools/foyer.sh rollback             # stock Home back, Foyer stays
TV=<tv-ip>:5555 tools/foyer.sh rollback --uninstall # also remove Foyer
```

Needs USB debugging on.

### Without a computer

In the TV's Settings:

- **If `lock` was never run**: Apps → Foyer → **Uninstall**. That also removes the Home button.
- **If `lock` was run**: first Apps → See all apps → **Show system apps** → *Google TV Home*
  (or *Android TV Home*) → **Enable**, then the setup wizard on Google TV
  (`com.google.android.tungsten.setupwraith`), and only then uninstall Foyer.
