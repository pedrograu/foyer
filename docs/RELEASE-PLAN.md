# Release plan

Plan for publishing Foyer to other people. Step 1 done except the backup; step 2 in progress.

## Decision: GitHub Releases first, Play Store later (maybe)

Distribute signed APKs on GitHub Releases, and keep `tools/foyer.sh install` as the main way
to install.

Why not the Play Store first:

- Google TV has no "choose default Home" setting. Foyer becomes the Home screen only because
  `foyer.sh lock` disables the stock launcher over adb. A Play install would be an ordinary app
  in the Apps row unless the user also runs the adb step.
- Play needs more work before the first release (see [Play Store](#later-play-store)).
- Anyone who wants Foyer as Home already needs a computer and adb, so installing the APK the
  same way costs them nothing extra.

## Steps

### 1. Real release signing key

Today `app/build.gradle.kts` signs release builds with this computer's debug key. Lose that key
or move to a new computer, and existing installs can't be updated without uninstalling (which
loses the Plex sign-in).

- [x] Generate a release key (`keytool -genkeypair ...`) **on the developer's machine**. It
      never goes into the repo, a chat, or a CI log.
- [ ] Back it up and store it off the everyday disk (a password manager or an offline copy).
      Losing it means users have to reinstall; leaking it means anyone can ship "updates".
- [x] Add a `release` signing config that reads the keystore path and passwords from
      `~/.gradle/gradle.properties` or environment variables. Fall back to the debug key when
      they're missing, so `assembleRelease` still works for contributors.
      Done: keystore at `~/.foyer-signing/foyer-release.jks` (alias `foyer`), password in the
      macOS Keychain item `foyer-release-keystore`, path in `~/.gradle/gradle.properties`.
      SHA-256: `DB:A7:A2:B0:AE:8E:D0:33:63:20:AA:8A:EC:C9:D5:7D:5F:62:8A:26:08:4B:4E:9F:FC:B7:1D:99:25:51:C5:4E`
- [ ] Reinstall once on every TV: the release-key build can't install over the debug-key build.
- [ ] Publish the key's SHA-256 certificate fingerprint in the README.

### 2. GitHub Releases

Releases go in the `pedrograu/foyer` repo itself, which must be public so anyone (and the
Downloader app) can fetch them.

- [x] MIT license (`LICENSE`).
- [ ] Make the repo public (GitHub → Settings → Danger Zone → Change visibility).

- [x] A release script (`tools/release.sh`) that:
  - runs `./gradlew testDebugUnitTest assembleRelease` and `tools/test/run.sh`
  - checks that `versionCode` / `versionName` were bumped and that a matching tag doesn't
    already exist
  - verifies the APK signature against the published fingerprint (`apksigner verify --print-certs`)
  - writes `foyer-<version>.apk` and its `.sha256`
- [ ] Tag `v<version>` on `main`, and create the release with `gh release create`, attaching
      the APK and checksum.
- [x] Use a stable "latest" download URL: every release also has a `foyer.apk` asset, at
      github.com/pedrograu/foyer/releases/latest/download/foyer.apk
- [x] `foyer.sh install --latest` downloads the newest release, checks its checksum and signer
      (`tools/apk-cert.py`, no Android SDK needed), then installs it. `install-tv`, `PROMPT.md`
      and the README use it; building from source is the fallback.
- [ ] README: an "Install" section linking the latest release, and the fingerprint.

If a build machine gets malware, its builds and keys can no longer be trusted, and users
have to move to a new key. So keep the key off the build machine's everyday
disk, publish checksums, and keep builds reproducible from a tag.

### 3. Short link and Downloader code

For people who want Foyer as an ordinary app, without a computer. A short link sits between
the Downloader code and GitHub, so moving the APKs elsewhere only means changing where the
short link points. The code people type keeps working.

Downloader installs Foyer as an app in the Apps row. Making it Home still needs `foyer.sh`.

- [ ] Create a short link that you can edit later (a kutt.to account, or a redirect on a domain
      you own), pointing to
      `github.com/pedrograu/foyer/releases/latest/download/foyer.apk`.
- [ ] Register a Downloader code for the short link (aftvnews.com/downloader, your own account),
      not for the GitHub URL.
- [ ] Test on a TV: Downloader → code → install, with "install unknown apps" allowed for
      Downloader.
- [ ] README: the code and the short link, labelled "try it as an app". Making it Home stays
      with `foyer.sh`.

### 4. In-app updater

Downloader users have no computer to run `foyer.sh install`, so without an updater they never
get fixes. Check for a newer release, show what changed, then hand the APK to
Android's install prompt. Android doesn't allow silent updates.

- [ ] `release.sh --publish` also uploads `foyer.json` to the release:
      `{versionCode, versionName, sha256, notes}`. The app reads
      `.../releases/latest/download/foyer.json`, which avoids GitHub's API rate limit.
- [ ] Check at most once a day, in the background, and never while something is playing. Show
      "Update available" in the menu, with the notes. Add "Check for updates" and
      "Automatic checks: on/off" to Foyer settings.
- [ ] On "Update": stream the APK to the app's cache over HTTPS, check its SHA-256 against
      `foyer.json`, and install it with `PackageInstaller`. Android itself refuses an APK signed
      with another key. Delete the file afterwards.
- [ ] Needs `REQUEST_INSTALL_PACKAGES`, and "install unknown apps" allowed for Foyer. The first
      time, open that settings screen with a short explanation. `foyer.sh install` grants it over
      adb (`appops set ... REQUEST_INSTALL_PACKAGES allow`), and `rollback` resets it. Add cases
      to `tools/test/run.sh`.
- [ ] Unit-test the `foyer.json` parsing and the version comparison. No Plex token is involved:
      this request goes to GitHub, not to Plex.
- [ ] Play builds (if ever) leave the updater out, because Play doesn't allow
      `REQUEST_INSTALL_PACKAGES` for self-updates.

### 5. Skip F-Droid for now

F-Droid builds and signs apps with its own key, which conflicts with our key and fingerprint,
and its future under Google's developer verification is the least clear. Revisit later.

## Watch: Android developer verification (2027)

Apps on certified Android devices must come from developers registered with Google (package
names and proof of the signing key). Apps from unregistered developers are blocked, except
through an "advanced flow" (developer mode, restart, 24-hour wait, then a warning per install).
Enforcement started on 2026-09-30 in Brazil, Indonesia, Singapore and Thailand; global in 2027.
The campaign against it is at keepandroidopen.org.

What Google's FAQ (developer.android.com/developer-verification, checked 2026-12-03) says for
Foyer:

- **adb installs** (`foyer.sh`) are exempt: "Apps installed using ADB won't require
  verification." Foyer's main install path is unaffected, registered or not.
- **Registration is not Play distribution.** Registered developers keep shipping APKs from
  GitHub or anywhere else. This does not push Foyer onto the Play Store.
- **TVs:** outside Play, enforcement "will only apply to mobile and tablet form factors" for now.
  Could change later.
- **Downloader / browser installs** are the only path at risk, if TVs get covered.
- **Two account types:**
  - Limited distribution: free, no government ID (needs a Google payments profile with a legal
    name), up to 50 devices that their owners approve. Enough for friends and family.
  - Full distribution: $25 and ID, no device limit.
- **If needed:** register, using the release key from step 1. Users would notice nothing.

- [ ] Recheck in 2027: whether TVs become covered outside Play.

## Later: Play Store

Only worth it if a Play install is useful even without being Home. Work needed:

- [ ] Developer account ($25, identity check). New personal accounts must run a **closed test
      with 12+ testers for 14 days** before production.
- [ ] Play App Signing with an upload key; build an AAB (`./gradlew bundleRelease`).
- [ ] Raise `targetSdk` (currently 34) to Play's current minimum and retest on a TV.
- [ ] Privacy policy at a public URL: the app talks to plex.tv, the user's Plex server,
      Open-Meteo, and ipapi.co (which sees the TV's IP address to guess its location).
- [ ] Data safety form: approximate location (from IP, via ipapi.co), Plex token (stored
      encrypted, never shared), no ads, no analytics.
- [ ] Turn on Android TV in Play Console (Advanced settings → Form factors), and pass the TV
      quality review (D-pad only, banner, no touchscreen required).
- [ ] Store listing: 512×512 icon, 1280×720 TV banner, 16:9 TV screenshots, descriptions,
      content rating. "Works with Plex" in the text is fine; no "Plex" in the title, no Plex
      logo.
- [ ] `SYSTEM_ALERT_WINDOW` is a restricted permission on Play. Justify it, or leave it out of
      the Play build (it only restarts Plex when Plex drops a title).
- [ ] Open question: how Google TV review treats an app that declares the `HOME` intent filter.
