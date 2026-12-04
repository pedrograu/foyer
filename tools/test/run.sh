#!/usr/bin/env bash
# Tests tools/foyer.sh against a simulated TV (tools/test/fake-adb.sh). Run: tools/test/run.sh
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
SCRIPT="$HERE/../foyer.sh"
FAILS=0

setup() {  # $1 = wifi owner
  export FAKE_TV; FAKE_TV="$(mktemp -d)"
  export FOYER_STATE_DIR="$FAKE_TV/state" FOYER_OLD_STATE_DIR="$FAKE_TV/old-state" ADB="$HERE/fake-adb.sh"
  printf '%s\n' com.google.android.apps.tv.launcherx com.google.android.tungsten.setupwraith com.plexapp.android > "$FAKE_TV/installed"
  : > "$FAKE_TV/disabled"; : > "$FAKE_TV/log"
  echo 34 > "$FAKE_TV/sdk"
  echo com.google.android.apps.tv.launcherx > "$FAKE_TV/home"
  echo "${1:-android.uid.system:1000}" > "$FAKE_TV/wifi_owner"
  touch "$FAKE_TV/app.apk"
}
run() { "$SCRIPT" "$@" > "$FAKE_TV/out" 2>&1; }
expect() {  # description, condition
  if eval "$2"; then echo "  ok   $1"; else echo "  FAIL $1"; FAILS=$((FAILS + 1)); echo "--- log:"; cat "$FAKE_TV/log"; echo "--- out:"; cat "$FAKE_TV/out"; fi
}

echo "Full cycle on Google TV: install → home → lock → rollback"
setup
run install "$FAKE_TV/app.apk"
expect "install keeps the stock Home"          '[[ $(cat $FAKE_TV/home) == com.google.android.apps.tv.launcherx ]]'
expect "original Home saved before changes"    'grep -q "ORIGINAL_HOME=com.google.android.apps.tv.launcherx" $FOYER_STATE_DIR/FAKE123.state'
expect "install lets Foyer reopen Plex"        'grep -qx "appops io.github.pedrograu.foyer SYSTEM_ALERT_WINDOW allow" $FAKE_TV/log'
expect "install lets Foyer update itself"      'grep -qx "appops io.github.pedrograu.foyer REQUEST_INSTALL_PACKAGES allow" $FAKE_TV/log'
run home
expect "home makes Foyer the Home app"         '[[ $(cat $FAKE_TV/home) == io.github.pedrograu.foyer ]]'
run lock --yes
expect "lock disables wizard, then launcher"   'diff <(grep ^disable $FAKE_TV/log) <(printf "disable com.google.android.tungsten.setupwraith\ndisable com.google.android.apps.tv.launcherx\n") >/dev/null'
expect "no crash-loop ordering"                '! grep -q CRASH-LOOP $FAKE_TV/log'
expect "disabled packages recorded in order"   'grep -q "DISABLED=com.google.android.tungsten.setupwraith com.google.android.apps.tv.launcherx" $FOYER_STATE_DIR/FAKE123.state'
run rollback --yes
expect "rollback re-enables launcher first"    '[[ $(grep ^enable $FAKE_TV/log | head -1) == "enable com.google.android.apps.tv.launcherx" ]]'
expect "rollback restores stock Home"          '[[ $(cat $FAKE_TV/home) == com.google.android.apps.tv.launcherx ]]'
expect "rollback re-enables setup wizard"      '! grep -q setupwraith $FAKE_TV/disabled'
expect "nothing left disabled"                 '[[ ! -s $FAKE_TV/disabled ]]'
expect "Foyer still installed"                 'grep -qx io.github.pedrograu.foyer $FAKE_TV/installed'
expect "rollback takes back the Plex reopening" 'grep -qx "appops io.github.pedrograu.foyer SYSTEM_ALERT_WINDOW default" $FAKE_TV/log'
expect "rollback takes back self-updates"      'grep -qx "appops io.github.pedrograu.foyer REQUEST_INSTALL_PACKAGES default" $FAKE_TV/log'
expect "rollback takes back restricted settings" 'grep -qx "appops io.github.pedrograu.foyer ACCESS_RESTRICTED_SETTINGS default" $FAKE_TV/log'

echo "Lock refuses when Wi-Fi belongs to the setup wizard"
setup com.google.android.tungsten.setupwraith
run install "$FAKE_TV/app.apk"; run home
run lock --yes || true
expect "nothing disabled"                      '! grep -q ^disable $FAKE_TV/log'
expect "explains the Wi-Fi problem"            'grep -q "Wi-Fi network belongs to the setup wizard" $FAKE_TV/out'

echo "Lock refuses unless Foyer is Home"
setup
run install "$FAKE_TV/app.apk"
run lock --yes || true
expect "nothing disabled"                      '! grep -q ^disable $FAKE_TV/log'

echo "Rollback --uninstall, and repeated runs keep the original Home"
setup
run install "$FAKE_TV/app.apk"; run home; run home; run install "$FAKE_TV/app.apk"
expect "original Home not overwritten"         'grep -q "ORIGINAL_HOME=com.google.android.apps.tv.launcherx" $FOYER_STATE_DIR/FAKE123.state'
run lock --yes; run rollback --uninstall --yes
expect "Foyer uninstalled"                     '! grep -qx io.github.pedrograu.foyer $FAKE_TV/installed'
expect "stock Home restored"                   '[[ $(cat $FAKE_TV/home) == com.google.android.apps.tv.launcherx ]]'

echo "State is saved in ~/.foyer by default"
setup
unset FOYER_STATE_DIR
HOME="$FAKE_TV/home-dir" run install "$FAKE_TV/app.apk"
expect "state file under ~/.foyer"             '[[ -f $FAKE_TV/home-dir/.foyer/FAKE123.state ]]'

echo "The TV keeps a copy of the saved state, so rollback works from another computer"
setup
run install "$FAKE_TV/app.apk"
expect "install leaves a copy on the TV"       'grep -q "ORIGINAL_HOME=com.google.android.apps.tv.launcherx" $FAKE_TV/tv_state'
run home; run lock --yes
expect "lock updates the TV copy"              'grep -q "DISABLED=com.google.android.tungsten.setupwraith com.google.android.apps.tv.launcherx" $FAKE_TV/tv_state'
export FOYER_STATE_DIR="$FAKE_TV/other-computer"
run status
expect "another computer reads the TV copy"    'grep -q "Disabled by this script: com.google.android.tungsten.setupwraith com.google.android.apps.tv.launcherx" $FAKE_TV/out'
run rollback --yes
expect "rollback from there restores Home"     '[[ $(cat $FAKE_TV/home) == com.google.android.apps.tv.launcherx ]] && [[ ! -s $FAKE_TV/disabled ]]'
expect "rollback removes the TV copy"          '[[ ! -f $FAKE_TV/tv_state ]]'
export FOYER_STATE_DIR="$FAKE_TV/state"

echo "A TV set up with an older foyer.sh gets its copy on the next run"
setup
mkdir -p "$FOYER_STATE_DIR"
printf 'ORIGINAL_HOME=com.google.android.apps.tv.launcherx\nDISABLED=com.google.android.apps.tv.launcherx\n' > "$FOYER_STATE_DIR/FAKE123.state"
run status
expect "copy written to the TV"                'grep -q "DISABLED=com.google.android.apps.tv.launcherx" $FAKE_TV/tv_state'

echo "~/.foyer lost: rollback still uses the TV copy"
setup
run install "$FAKE_TV/app.apk"; run home; run lock --yes
rm -rf "$FOYER_STATE_DIR"
run rollback --yes
expect "everything re-enabled, stock Home back" '[[ $(cat $FAKE_TV/home) == com.google.android.apps.tv.launcherx ]] && [[ ! -s $FAKE_TV/disabled ]]'

echo "A computer with an older foyer.sh: the two records are merged"
setup
mkdir -p "$FOYER_STATE_DIR"
printf 'ORIGINAL_HOME=com.google.android.apps.tv.launcherx\nDISABLED=com.example.extra\n' > "$FOYER_STATE_DIR/FAKE123.state"
printf 'ORIGINAL_HOME=com.example.other\nDISABLED=com.google.android.apps.tv.launcherx\nMODEL=Fake Box\n' > "$FAKE_TV/tv_state"
run status
expect "this computer's original Home kept"    'grep -q "ORIGINAL_HOME=com.google.android.apps.tv.launcherx" $FOYER_STATE_DIR/FAKE123.state'
expect "disabled packages from both"           'grep -q "DISABLED=com.example.extra com.google.android.apps.tv.launcherx" $FOYER_STATE_DIR/FAKE123.state'
expect "merged record written back to the TV"  'grep -q "DISABLED=com.example.extra com.google.android.apps.tv.launcherx" $FAKE_TV/tv_state && grep -q "MODEL=Fake Box" $FAKE_TV/tv_state'

echo "A TV whose stock launcher keeps Home: home turns on Foyer's Home button, rollback turns it off"
setup
echo com.google.android.apps.tv.launcherx > "$FAKE_TV/stubborn"
echo com.example/.Reader > "$FAKE_TV/a11y"
run install "$FAKE_TV/app.apk"; run home
expect "Home button added to the services on"  '[[ $(cat $FAKE_TV/a11y) == com.example/.Reader:io.github.pedrograu.foyer/io.github.pedrograu.foyer.home.HomeButtonService ]] && grep -q "a11y enabled" $FAKE_TV/log'
expect "nothing disabled"                      '! grep -q ^disable $FAKE_TV/log'
expect "restricted settings allowed first"     '[[ $(grep -nx "appops io.github.pedrograu.foyer ACCESS_RESTRICTED_SETTINGS allow" $FAKE_TV/log | cut -d: -f1) -lt $(grep -n "^a11y com" $FAKE_TV/log | cut -d: -f1) ]]'
run home
expect "running home again adds it once"       '[[ $(grep -c "^a11y com" $FAKE_TV/log) == 1 ]]'
run rollback --yes
expect "rollback keeps the other service only" '[[ $(cat $FAKE_TV/a11y) == com.example/.Reader ]]'
expect "stock Home restored"                   '[[ $(cat $FAKE_TV/home) == com.google.android.apps.tv.launcherx ]]'

echo "A TV where the Home role works: no Home button"
setup
run install "$FAKE_TV/app.apk"; run home
expect "Home button left off"                  '! grep -q ^a11y $FAKE_TV/log'
run rollback --yes
expect "rollback leaves accessibility alone"   '! grep -q ^a11y $FAKE_TV/log'

echo "Classic Android TV (no setup wizard)"
setup
printf '%s\n' com.google.android.tvlauncher com.plexapp.android > "$FAKE_TV/installed"
echo com.google.android.tvlauncher > "$FAKE_TV/home"
run install "$FAKE_TV/app.apk"; run home; run lock --yes
expect "only the launcher is disabled"         '[[ $(grep -c ^disable $FAKE_TV/log) == 1 ]] && grep -q "disable com.google.android.tvlauncher" $FAKE_TV/log'
run rollback --yes
expect "stock Home restored"                   '[[ $(cat $FAKE_TV/home) == com.google.android.tvlauncher ]] && [[ ! -s $FAKE_TV/disabled ]]'

echo "Default APK: the optimized build when there is one, else the debug build"
setup
export FOYER_APK_DIR="$FAKE_TV/apk"; mkdir -p "$FOYER_APK_DIR/debug" "$FOYER_APK_DIR/release"
touch "$FOYER_APK_DIR/debug/app-debug.apk"
run install
expect "debug build used when it is the only one" 'grep -q "install .*debug/app-debug.apk" $FAKE_TV/log'
touch "$FOYER_APK_DIR/release/app-release.apk"
run install
expect "release build preferred"                'grep -q "install .*release/app-release.apk" $FAKE_TV/log'
unset FOYER_APK_DIR

echo "Android 11 TV without 'cmd role get-role-holders': Home is found another way"
setup
touch "$FAKE_TV/no_get_role"; echo 30 > "$FAKE_TV/sdk"
run check
expect "check works and shows the Home app"     'grep -q "Home app now:  com.google.android.apps.tv.launcherx" $FAKE_TV/out'
run install "$FAKE_TV/app.apk"
expect "original Home saved from resolver"      'grep -q "ORIGINAL_HOME=com.google.android.apps.tv.launcherx" $FOYER_STATE_DIR/FAKE123.state'

echo "Moving from TV Home (the old name) to Foyer, with the stock launcher disabled"
setup
printf '%s\n' com.google.android.tvlauncher com.plexapp.android io.github.pedrograu.tvhome > "$FAKE_TV/installed"
echo com.google.android.tvlauncher > "$FAKE_TV/disabled"
echo io.github.pedrograu.tvhome > "$FAKE_TV/home"
mkdir -p "$FOYER_OLD_STATE_DIR"
printf 'ORIGINAL_HOME=com.google.android.tvlauncher\nDISABLED=com.google.android.tvlauncher\n' > "$FOYER_OLD_STATE_DIR/FAKE123.state"
run install "$FAKE_TV/app.apk"
expect "old state adopted, launcher still recorded" 'grep -q "DISABLED=com.google.android.tvlauncher" $FOYER_STATE_DIR/FAKE123.state && grep -q "ORIGINAL_HOME=com.google.android.tvlauncher" $FOYER_STATE_DIR/FAKE123.state'
expect "old state file left in place"          '[[ -f $FOYER_OLD_STATE_DIR/FAKE123.state ]]'
run remove-old --yes || true
expect "remove-old refuses while TV Home is Home" 'grep -qx io.github.pedrograu.tvhome $FAKE_TV/installed && ! grep -q ^uninstall $FAKE_TV/log'
run home
run remove-old --yes
expect "remove-old uninstalls TV Home"         '! grep -qx io.github.pedrograu.tvhome $FAKE_TV/installed'
expect "Foyer stays installed and Home"        'grep -qx io.github.pedrograu.foyer $FAKE_TV/installed && [[ $(cat $FAKE_TV/home) == io.github.pedrograu.foyer ]]'
expect "launcher left disabled"                'grep -qx com.google.android.tvlauncher $FAKE_TV/disabled'
run remove-old --yes
expect "running it again is harmless"          'grep -q "Nothing to remove" $FAKE_TV/out'
run rollback --yes
expect "rollback brings back the stock launcher" '[[ $(cat $FAKE_TV/home) == com.google.android.tvlauncher ]] && [[ ! -s $FAKE_TV/disabled ]]'
run install "$FAKE_TV/app.apk"
expect "install after rollback ignores old state" '! grep -q DISABLED= $FOYER_STATE_DIR/FAKE123.state && ! grep -q "Copied this TV" $FAKE_TV/out'

echo "remove-old never leaves rollback pointing at TV Home"
setup
printf '%s\n' com.google.android.tvlauncher io.github.pedrograu.tvhome > "$FAKE_TV/installed"
echo io.github.pedrograu.tvhome > "$FAKE_TV/home"
mkdir -p "$FOYER_OLD_STATE_DIR"
echo ORIGINAL_HOME=io.github.pedrograu.tvhome > "$FOYER_OLD_STATE_DIR/FAKE123.state"
run install "$FAKE_TV/app.apk"; run home; run remove-old --yes
expect "original Home is the stock launcher"   'grep -q "ORIGINAL_HOME=com.google.android.tvlauncher" $FOYER_STATE_DIR/FAKE123.state'

echo "install --latest: downloads the newest release and checks it before installing"
sha() { if command -v sha256sum >/dev/null 2>&1; then sha256sum "$1"; else shasum -a 256 "$1"; fi | cut -d' ' -f1; }
fake_release() {  # $1 = certificate the APK is signed with; $2 = "tampered" to break the checksum
  REL="$FAKE_TV/release"; mkdir -p "$REL"
  python3 -I "$HERE/make-fake-apk.py" "$REL/foyer.apk" "$1"
  printf '%s  foyer.apk\n' "$(sha "$REL/foyer.apk")" > "$REL/SHA256SUMS"
  [[ "${2:-}" == tampered ]] && printf 'x' >> "$REL/foyer.apk"
  export FOYER_RELEASE_URL="file://$REL"
}
export FOYER_RELEASE_CERT_SHA256; FOYER_RELEASE_CERT_SHA256="$(python3 -I -c "import hashlib; print(hashlib.sha256(b'release-cert').hexdigest())")"
setup; fake_release release-cert
run install --latest
expect "release installed"                     'grep -q "^install .*/foyer.apk$" $FAKE_TV/log && grep -qx io.github.pedrograu.foyer $FAKE_TV/installed'
expect "download deleted afterwards"           '[[ ! -e $(sed -n "s/^install //p" $FAKE_TV/log) ]]'
setup; fake_release release-cert tampered
run install --latest || true
expect "checksum mismatch: nothing installed"  '! grep -q ^install $FAKE_TV/log && grep -q checksum $FAKE_TV/out'
setup; fake_release someone-elses-cert
run install --latest || true
expect "other signer: nothing installed"       '! grep -q ^install $FAKE_TV/log && grep -q "release key" $FAKE_TV/out'
setup; export FOYER_RELEASE_URL="file://$FAKE_TV/no-release"
run install --latest || true
expect "no release: nothing installed"         '! grep -q ^install $FAKE_TV/log && grep -q "download the latest release" $FAKE_TV/out'
unset FOYER_RELEASE_URL FOYER_RELEASE_CERT_SHA256

echo
if (( FAILS )); then echo "$FAILS check(s) failed"; exit 1; else echo "All checks passed"; fi
