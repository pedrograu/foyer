#!/usr/bin/env bash
# Foyer device helper: install, make Home, lock, and roll back, safely and in order.
#
#   tools/foyer.sh connect <tv-ip>      connect over the network (accept the prompt on the TV)
#   tools/foyer.sh check                show the device, current Home app and what would change
#   tools/foyer.sh install [apk]        install or update Foyer from a local build (does not change Home)
#   tools/foyer.sh install --latest     download the newest release, check it, and install it
#   tools/foyer.sh home                 make Foyer the Home app, with its Home button where the TV needs it
#   tools/foyer.sh lock [--yes]         last resort: disable the stock launcher so it can't take Home back
#   tools/foyer.sh rollback [--uninstall] [--yes]
#                                        undo everything: stock launcher back as Home
#   tools/foyer.sh status               Home app and what this script has disabled
#   tools/foyer.sh remove-old [--yes]   uninstall TV Home, Foyer's old name (Foyer must be Home)
#
# Before changing anything, the device's original state is saved in ~/.foyer/<device>.state
# (original Home app, and every package disabled, in order), with a copy on the TV in
# /data/local/tmp/foyer.state so `rollback` also works from another computer. `rollback` reads it.
# With several devices connected, pick one with TV=<ip>:5555.
set -euo pipefail

PKG="io.github.pedrograu.foyer"
# Foyer was called TV Home, with this package and state in ~/.tvhome; it is a separate app to Android.
OLD_PKG="io.github.pedrograu.tvhome"
GTV_LAUNCHER="com.google.android.apps.tv.launcherx"
ATV_LAUNCHER="com.google.android.tvlauncher"
SETUP_WIZARD="com.google.android.tungsten.setupwraith"
HOME_BUTTON="$PKG/$PKG.home.HomeButtonService"
STATE_DIR="${FOYER_STATE_DIR:-$HOME/.foyer}"
OLD_STATE_DIR="${FOYER_OLD_STATE_DIR:-$HOME/.tvhome}"
DEVICE_STATE="/data/local/tmp/foyer.state"
ADB="${ADB:-adb}"
# The optimized (release) build is much faster on TV hardware; the debug build is a fallback.
APK_DIR="${FOYER_APK_DIR:-$(cd "$(dirname "$0")/.." && pwd)/app/build/outputs/apk}"
TOOLS_DIR="$(cd "$(dirname "$0")" && pwd)"
RELEASE_URL="${FOYER_RELEASE_URL:-https://github.com/pedrograu/foyer/releases/latest/download}"
# SHA-256 of Foyer's release signing certificate (also used by tools/release.sh).
RELEASE_CERT_SHA256="${FOYER_RELEASE_CERT_SHA256:-dba7a2b0ae8ed0336320aa8aecc9d57d5f628a26084b4e9ffcb71d992551c54e}"
default_apk() {
  if [[ -f "$APK_DIR/release/app-release.apk" ]]; then echo "$APK_DIR/release/app-release.apk"
  else echo "$APK_DIR/debug/app-debug.apk"; fi
}

# ---------- output ----------
say()  { printf '%s\n' "$*"; }
ok()   { printf '  \033[32m✓\033[0m %s\n' "$*"; }
warn() { printf '  \033[33m!\033[0m %s\n' "$*"; }
die()  { printf '\033[31mError:\033[0m %s\n' "$*" >&2; exit 1; }

confirm() {
  [[ "${ASSUME_YES:-0}" == 1 ]] && return 0
  local reply
  read -r -p "$1 [y/N] " reply
  [[ "$reply" =~ ^[Yy]$ ]]
}

# ---------- adb ----------
need_adb() { command -v "$ADB" >/dev/null 2>&1 || die "adb not found. Install Android platform-tools first."; }
a()  { if [[ -n "${TV:-}" ]]; then "$ADB" -s "$TV" "$@"; else "$ADB" "$@"; fi; }
sh_() { a shell "$@" | tr -d '\r'; }

require_device() {
  need_adb
  local state
  state="$(a get-state 2>&1 || true)"
  case "$state" in
    device) ;;
    *unauthorized*) die "The TV hasn't allowed this computer yet. Accept the 'Allow USB debugging?' prompt on the TV." ;;
    *more\ than\ one*) die "Several devices are connected. Choose one with TV=<ip>:5555 $0 ..." ;;
    *) die "No TV connected. Run: $0 connect <tv-ip>" ;;
  esac
  sync_device_state
}

sdk()        { sh_ getprop ro.build.version.sdk; }
device_id()  {
  local id
  id="$(sh_ getprop ro.serialno)"
  [[ -z "$id" ]] && id="$(sh_ getprop ro.product.model | tr ' ' '_')"
  printf '%s' "$id"
}
installed()  { sh_ pm list packages "$1" | grep -x "package:$1" >/dev/null; }
disabled()   { sh_ pm list packages -d "$1" | grep -x "package:$1" >/dev/null; }
enabled()    { installed "$1" && ! disabled "$1"; }

home_app() {
  local holder=""
  # Some Android 11 TVs have no `get-role-holders`; fall back to asking which app handles Home.
  if (( $(sdk) >= 29 )); then
    holder="$(sh_ cmd role get-role-holders --user 0 android.app.role.HOME 2>/dev/null | head -n 1 || true)"
    [[ "$holder" == *nknown* || "$holder" == *rror* ]] && holder=""
  fi
  if [[ -z "$holder" ]] && (( $(sdk) >= 29 )); then
    holder="$(sh_ dumpsys role | grep -A3 'name=android.app.role.HOME' | sed -n 's/.*holders=//p' | head -n 1 || true)"
  fi
  if [[ -z "$holder" ]]; then
    holder="$(sh_ cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME \
      | tail -n 1 | cut -d/ -f1)"
  fi
  printf '%s\n' "$holder"
}

stock_launcher() {
  if installed "$GTV_LAUNCHER"; then echo "$GTV_LAUNCHER"
  elif installed "$ATV_LAUNCHER"; then echo "$ATV_LAUNCHER"
  else state_get ORIGINAL_HOME
  fi
}

is_google_tv() { installed "$GTV_LAUNCHER"; }

set_home() {
  local pkg="$1"
  if (( $(sdk) >= 29 )); then
    sh_ cmd role add-role-holder --user 0 android.app.role.HOME "$pkg" >/dev/null
  else
    warn "Android $(sh_ getprop ro.build.version.release) can't switch Home from adb."
    warn "Press Home on the remote and choose the app, or use Settings → Apps → Default apps → Home app."
  fi
}

opens_foyer() {
  [[ "$(sh_ cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME \
    | tail -n 1 | cut -d/ -f1)" == "$PKG" ]]
}

enabled_services() { sh_ settings get secure enabled_accessibility_services | grep -v '^null$' || true; }

home_button_on() { [[ ":$(enabled_services):" == *":$HOME_BUTTON:"* ]]; }

turn_on_home_button() {
  local list; list="$(enabled_services)"
  # Android 13+ removes the service of an app installed from a downloaded file right after it is
  # turned on, unless restricted settings are allowed for that app.
  if (( $(sdk) >= 33 )); then sh_ appops set "$PKG" ACCESS_RESTRICTED_SETTINGS allow >/dev/null 2>&1 || true; fi
  sh_ settings put secure enabled_accessibility_services "'${list:+$list:}$HOME_BUTTON'" >/dev/null
  sh_ settings put secure accessibility_enabled 1 >/dev/null
}

turn_off_home_button() {
  home_button_on || return 0
  local list; list="$(enabled_services | tr ':' '\n' | grep -vx "$HOME_BUTTON" | paste -sd: - || true)"
  if [[ -n "$list" ]]; then sh_ settings put secure enabled_accessibility_services "'$list'" >/dev/null
  else sh_ settings delete secure enabled_accessibility_services >/dev/null; fi
  ok "Turned off Foyer's Home button"
}

go_home() { sh_ am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null || true; }

# ---------- saved state ----------
state_file() { echo "$STATE_DIR/$(device_id).state"; }
state_get()  { local f; f="$(state_file)"; [[ -f "$f" ]] && grep -E "^$1=" "$f" | tail -n 1 | cut -d= -f2- || true; }
state_set()  {
  local f; f="$(state_file)"
  mkdir -p "$STATE_DIR"; touch "$f"
  grep -vE "^$1=" "$f" > "$f.tmp" || true
  printf '%s=%s\n' "$1" "$2" >> "$f.tmp"
  mv "$f.tmp" "$f"
  a push "$f" "$DEVICE_STATE" >/dev/null 2>&1 || warn "Couldn't keep a copy of the saved state on the TV"
}

# The TV's copy is written with every change, so it is never older than this computer's,
# unless another computer ran an older foyer.sh: merge, keeping every disabled package.
sync_device_state() {
  local f remote; f="$(state_file)"
  remote="$(sh_ cat "$DEVICE_STATE" 2>/dev/null | grep -E '^[A-Z_]+=' || true)"
  if [[ -z "$remote" ]]; then
    [[ -f "$f" ]] && { a push "$f" "$DEVICE_STATE" >/dev/null 2>&1 || warn "Couldn't keep a copy of the saved state on the TV"; }
    return 0
  fi
  if [[ ! -f "$f" ]]; then
    mkdir -p "$STATE_DIR"; printf '%s\n' "$remote" > "$f"
    ok "Copied this TV's saved state from the TV to $f"
    return
  fi
  local key value
  while IFS='=' read -r key value; do
    case "$key" in
      DISABLED) for pkg in $value; do record_disabled "$pkg"; done ;;
      *) [[ -n "$(state_get "$key")" ]] || state_set "$key" "$value" ;;
    esac
  done <<< "$remote"
}

# State saved under the old name still describes this TV (e.g. a launcher it disabled):
# copy it once. It is copied, never moved, so the old file stays as it was. After a rollback
# it no longer describes the TV, so it is never copied again.
adopt_old_state() {
  local f old; f="$(state_file)"; old="$OLD_STATE_DIR/$(device_id).state"
  if [[ ! -f "$f" && ! -f "$f.rolled-back" && -f "$old" ]]; then
    mkdir -p "$STATE_DIR"; cp "$old" "$f"
    ok "Copied this TV's saved state from $old"
  fi
}

# Saves the original Home app once. Later runs never overwrite it, so rollback
# always returns to what the TV had before Foyer.
save_original_state() {
  adopt_old_state
  if [[ -z "$(state_get ORIGINAL_HOME)" ]]; then
    local home; home="$(home_app)"
    [[ "$home" == "$PKG" || -z "$home" ]] && home="$(stock_launcher)"
    state_set ORIGINAL_HOME "$home"
    state_set MODEL "$(sh_ getprop ro.product.model)"
    ok "Saved original state to $(state_file) (Home app: $home)"
  fi
}

record_disabled() {
  local list; list="$(state_get DISABLED)"
  [[ " $list " == *" $1 "* ]] || state_set DISABLED "${list:+$list }$1"
}

disable_pkg() {
  local pkg="$1"
  if disabled "$pkg"; then ok "$pkg already disabled"; record_disabled "$pkg"; return; fi
  sh_ pm disable-user --user 0 "$pkg" >/dev/null
  disabled "$pkg" || die "Could not disable $pkg"
  record_disabled "$pkg"
  ok "Disabled $pkg"
}

enable_pkg() {
  local pkg="$1"
  installed "$pkg" || return 0
  if disabled "$pkg"; then
    sh_ pm enable --user 0 "$pkg" >/dev/null
    disabled "$pkg" && die "Could not re-enable $pkg"
    ok "Re-enabled $pkg"
  fi
}

# Wi-Fi networks saved during first setup can belong to the Google TV setup wizard;
# disabling the wizard then deletes them and the TV drops off the network.
wifi_owned_by_wizard() { sh_ dumpsys wifi | grep -o 'cname=[^ ]*' | grep "$SETUP_WIZARD" >/dev/null; }

# ---------- commands ----------
cmd_connect() {
  need_adb
  local ip="${1:-}"; [[ -n "$ip" ]] || die "Usage: $0 connect <tv-ip>"
  [[ "$ip" == *:* ]] || ip="$ip:5555"
  "$ADB" connect "$ip"
  say "If the TV shows 'Allow USB debugging?', choose Allow (tick 'Always allow from this computer')."
  say "Then run: TV=$ip $0 check"
}

cmd_check() {
  require_device
  local sdk_v home stock
  sdk_v="$(sdk)"; home="$(home_app)"; stock="$(stock_launcher)"
  say "Device:        $(sh_ getprop ro.product.manufacturer) $(sh_ getprop ro.product.model)"
  say "Android:       $(sh_ getprop ro.build.version.release) (API $sdk_v)"
  say "System:        $(is_google_tv && echo 'Google TV' || echo 'Android TV')"
  say "Home app now:  ${home:-unknown}"
  say "Stock launcher: ${stock:-not found} $(disabled "$stock" 2>/dev/null && echo '(disabled)' || true)"
  say "Foyer:         $(installed "$PKG" && echo installed || echo 'not installed')"
  (( sdk_v >= 26 )) || warn "Android 8.0 or newer is required."
  (( sdk_v >= 29 )) || warn "Android 8/9: Home must be chosen on the TV (the script can't switch it)."
  if is_google_tv && enabled "$SETUP_WIZARD"; then
    if wifi_owned_by_wizard; then
      warn "Your Wi-Fi network was saved by the setup wizard. Before 'lock', forget the network and"
      warn "join it again in Settings → Network & Internet, then re-run check."
    else
      ok "Wi-Fi network is safe to keep when the setup wizard is disabled"
    fi
  fi
  [[ -f "$(state_file)" ]] && say "Saved state:   $(state_file)"
  return 0
}

# Foyer hands titles to Plex; when Plex was not running it drops them, and Foyer restarts it
# from the background. Android allows that only to apps with "Display over other apps", which a
# TV can grant only over adb. Not essential: without it Foyer still works, minus the restart.
allow_background_starts() {
  if sh_ appops set "$PKG" SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1; then
    ok "Allowed Foyer to reopen Plex when Plex drops a title"
  else
    warn "Couldn't allow Foyer to reopen Plex; titles may sometimes open to a black screen"
  fi
}

allow_self_update() {
  if sh_ appops set "$PKG" REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1; then
    ok "Allowed Foyer to install its own updates"
  else
    warn "Couldn't allow Foyer to install its own updates; update with: $0 install --latest"
  fi
}

sha256_of() {
  if command -v sha256sum >/dev/null 2>&1; then sha256sum "$1" | cut -d' ' -f1
  else shasum -a 256 "$1" | cut -d' ' -f1; fi
}

# Downloads the newest release into LATEST_APK, refusing it unless its checksum matches the
# release's SHA256SUMS and it's signed with Foyer's release key.
download_latest() {
  command -v curl >/dev/null 2>&1 || die "curl not found."
  command -v python3 >/dev/null 2>&1 || die "python3 not found; it's needed to check who signed the APK."
  local dir; dir="$(mktemp -d)"
  trap "rm -rf '$dir'" EXIT
  curl -fsSL -o "$dir/foyer.apk" "$RELEASE_URL/foyer.apk" \
    && curl -fsSL -o "$dir/SHA256SUMS" "$RELEASE_URL/SHA256SUMS" \
    || die "Couldn't download the latest release from $RELEASE_URL."
  local expected; expected="$(awk '$2 == "foyer.apk" { print $1 }' "$dir/SHA256SUMS")"
  [[ -n "$expected" && "$(sha256_of "$dir/foyer.apk")" == "$expected" ]] \
    || die "The downloaded APK doesn't match the release's checksum. Nothing was installed."
  local cert; cert="$(python3 -I "$TOOLS_DIR/apk-cert.py" "$dir/foyer.apk")" \
    || die "Couldn't read who signed the downloaded APK. Nothing was installed."
  [[ "$cert" == "$RELEASE_CERT_SHA256" ]] \
    || die "The downloaded APK isn't signed with Foyer's release key. Nothing was installed."
  ok "Downloaded the latest release and checked its checksum and signer"
  LATEST_APK="$dir/foyer.apk"
}

cmd_install() {
  require_device
  local apk
  if [[ "${1:-}" == --latest ]]; then download_latest; apk="$LATEST_APK"
  else apk="${1:-$(default_apk)}"; fi
  [[ -f "$apk" ]] || die "APK not found: $apk. Build it with ./gradlew assembleRelease, or pass the APK path."
  (( $(sdk) >= 26 )) || die "Android 8.0 or newer is required."
  save_original_state
  local out
  out="$(a install -r "$apk" 2>&1 || true)"
  if [[ "$out" == *Success* ]]; then
    allow_background_starts
    allow_self_update
    ok "Foyer installed. Open it from the Apps list to try it (Home is unchanged)."
  elif [[ "$out" == *INSTALL_FAILED_UPDATE_INCOMPATIBLE* ]]; then
    die "This APK is signed with a different key than the installed one. Run '$0 rollback --uninstall' first (you'll need to sign in to Plex again)."
  else
    die "Install failed: $out"
  fi
}

cmd_home() {
  require_device
  installed "$PKG" || die "Foyer isn't installed. Run: $0 install"
  save_original_state
  (( $(sdk) >= 29 )) && set_home "$PKG"
  go_home
  if opens_foyer; then
    ok "Foyer is now the Home app. Press Home on the remote to check."
  elif home_button_on; then
    ok "Foyer's Home button is on. Press Home on the remote to check."
  else
    turn_on_home_button
    home_button_on || die "Couldn't turn on Foyer's Home button. Home still opens the stock home screen."
    ok "This TV keeps its own Home screen, so Foyer's Home button is on. Press Home on the remote to check."
  fi
}

cmd_lock() {
  require_device
  [[ "$(home_app)" == "$PKG" ]] || die "Foyer must be the Home app first. Run: $0 home"
  save_original_state
  local stock; stock="$(stock_launcher)"
  [[ -n "$stock" && "$stock" != "$PKG" ]] || die "Couldn't find the stock launcher."

  say "This disables:"
  if is_google_tv && enabled "$SETUP_WIZARD"; then say "  1. $SETUP_WIZARD (Google TV setup wizard)"; fi
  say "  - $stock (stock home screen)"
  say "Undo any time with: $0 rollback"
  confirm "Continue?" || die "Cancelled. Nothing changed."

  # Order matters on Google TV: the setup wizard goes first. If the launcher is disabled
  # while the wizard is enabled, the wizard takes over Home and can crash-loop the system.
  if is_google_tv && enabled "$SETUP_WIZARD"; then
    wifi_owned_by_wizard && die "Your Wi-Fi network belongs to the setup wizard; disabling it would drop the TV off the network. Forget the network and join it again in Settings, then retry."
    disable_pkg "$SETUP_WIZARD"
  fi
  disable_pkg "$stock"
  go_home
  [[ "$(home_app)" == "$PKG" ]] && ok "Locked: Foyer is the only Home app." || warn "Home is now $(home_app). Run: $0 rollback"
}

cmd_rollback() {
  require_device
  local uninstall=0
  for arg in "$@"; do [[ "$arg" == "--uninstall" ]] && uninstall=1; done
  local original stock disabled_list
  original="$(state_get ORIGINAL_HOME)"
  stock="$(stock_launcher)"
  [[ -z "$original" || "$original" == "$PKG" ]] && original="$stock"
  disabled_list="$(state_get DISABLED)"

  say "Rolling back $(sh_ getprop ro.product.model): Home → ${original:-stock launcher}"
  confirm "Continue?" || die "Cancelled. Nothing changed."

  # Reverse order of 'lock': stock launcher first, then the setup wizard, then anything else.
  [[ -n "$original" ]] && enable_pkg "$original"
  [[ -n "$stock" && "$stock" != "$original" ]] && enable_pkg "$stock"
  turn_off_home_button
  [[ -n "$original" ]] && set_home "$original"
  enable_pkg "$SETUP_WIZARD"
  for pkg in $disabled_list; do enable_pkg "$pkg"; done

  if (( uninstall )); then
    a uninstall "$PKG" >/dev/null 2>&1 && ok "Uninstalled Foyer" || warn "Foyer was not installed"
  else
    sh_ appops set "$PKG" SYSTEM_ALERT_WINDOW default >/dev/null 2>&1 || true
    sh_ appops set "$PKG" REQUEST_INSTALL_PACKAGES default >/dev/null 2>&1 || true
    sh_ appops set "$PKG" ACCESS_RESTRICTED_SETTINGS default >/dev/null 2>&1 || true
  fi
  go_home
  ok "Home app is now $(home_app)"
  if [[ -f "$(state_file)" ]]; then mv "$(state_file)" "$(state_file).rolled-back"; fi
  sh_ rm -f "$DEVICE_STATE" >/dev/null 2>&1 || true
  say "Done. Remember to turn USB debugging off when you're finished."
}

cmd_remove_old() {
  require_device
  installed "$OLD_PKG" || { ok "TV Home ($OLD_PKG) isn't installed. Nothing to remove."; return 0; }
  installed "$PKG" || die "Foyer isn't installed. Run: $0 install, then $0 home"
  # Removing the Home app would leave the TV without one if the stock launcher is disabled.
  [[ "$(home_app)" == "$PKG" ]] || die "Foyer must be the Home app first. Run: $0 home"
  save_original_state
  # Rollback must never return to an app that is gone.
  if [[ "$(state_get ORIGINAL_HOME)" == "$OLD_PKG" ]]; then
    local stock; stock="$(stock_launcher)"
    [[ -n "$stock" && "$stock" != "$OLD_PKG" ]] || die "Couldn't find the stock launcher to roll back to."
    state_set ORIGINAL_HOME "$stock"
  fi

  say "This uninstalls TV Home ($OLD_PKG), Foyer's old name. Its Plex sign-in and settings go with it."
  confirm "Continue?" || die "Cancelled. Nothing changed."
  a uninstall "$OLD_PKG" >/dev/null 2>&1 || true
  installed "$OLD_PKG" && die "Could not uninstall $OLD_PKG"
  ok "Uninstalled TV Home"
  go_home
}

cmd_status() {
  require_device
  say "Home app:  $(home_app)"
  say "Disabled by this script: $(state_get DISABLED)"
  say "Original Home app:       $(state_get ORIGINAL_HOME)"
}

main() {
  local cmd="${1:-help}"; shift || true
  local args=()
  for arg in "$@"; do
    if [[ "$arg" == "--yes" || "$arg" == "-y" ]]; then ASSUME_YES=1; else args+=("$arg"); fi
  done
  case "$cmd" in
    connect)  cmd_connect "${args[@]+"${args[@]}"}" ;;
    check)    cmd_check ;;
    install)  cmd_install "${args[@]+"${args[@]}"}" ;;
    home)     cmd_home ;;
    lock)     cmd_lock ;;
    rollback) cmd_rollback "${args[@]+"${args[@]}"}" ;;
    status)   cmd_status ;;
    remove-old) cmd_remove_old ;;
    *) sed -n '2,16p' "$0" | sed 's/^# \{0,1\}//' ;;
  esac
}

main "$@"
