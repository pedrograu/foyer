#!/usr/bin/env bash
# Simulates just enough of `adb` for tools/test/run.sh: a TV whose packages, Home role and
# Wi-Fi owner live in files under $FAKE_TV. Every state-changing call is appended to
# $FAKE_TV/log so tests can check the order of operations.
set -euo pipefail
D="${FAKE_TV:?}"
[[ "${1:-}" == "-s" ]] && shift 2

pkgs()     { cat "$D/installed"; }
is_dis()   { grep -qx "$1" "$D/disabled" 2>/dev/null; }

case "${1:-}" in
  connect) echo "connected to $2"; exit 0 ;;
  get-state) echo device; exit 0 ;;
  install) echo "io.github.pedrograu.foyer" >> "$D/installed"; echo "install $3" >> "$D/log"; echo Success; exit 0 ;;
  push) [[ "$3" == /data/local/tmp/foyer.state ]] || { echo "fake adb: can't push to $3" >&2; exit 1; }
        cp "$2" "$D/tv_state"; echo "push $3" >> "$D/log"; exit 0 ;;
  uninstall) grep -vx "$2" "$D/installed" > "$D/i.tmp" || true; mv "$D/i.tmp" "$D/installed"; echo "uninstall $2" >> "$D/log"; echo Success; exit 0 ;;
  shell) shift ;;
  *) echo "fake adb: unsupported $*" >&2; exit 1 ;;
esac

case "$*" in
  "getprop ro.build.version.sdk") cat "$D/sdk" ;;
  "getprop ro.build.version.release") echo 14 ;;
  "getprop ro.serialno") echo FAKE123 ;;
  "getprop ro.product.model") echo "Fake Box" ;;
  "getprop ro.product.manufacturer") echo Fake ;;
  "pm list packages -d "*) p="${!#}"; is_dis "$p" && echo "package:$p" || true ;;
  "pm list packages "*) p="${!#}"; pkgs | grep -x "$p" | sed 's/^/package:/' || true ;;
  "pm disable-user --user 0 "*)
    p="${!#}"
    # A Google TV with the launcher disabled while the setup wizard is enabled crash-loops.
    if [[ "$p" == com.google.android.apps.tv.launcherx ]] && ! is_dis com.google.android.tungsten.setupwraith; then
      echo "CRASH-LOOP: launcher disabled before setup wizard" >> "$D/log"
    fi
    echo "$p" >> "$D/disabled"; echo "disable $p" >> "$D/log"; echo "Package $p new state: disabled-user" ;;
  "pm enable --user 0 "*)
    p="${!#}"; grep -vx "$p" "$D/disabled" > "$D/d.tmp" || true; mv "$D/d.tmp" "$D/disabled"
    echo "enable $p" >> "$D/log"; echo "Package $p new state: enabled" ;;
  "cmd role get-role-holders --user 0 android.app.role.HOME")
    if [[ -f "$D/no_get_role" ]]; then echo "Unknown command: get-role-holders"; exit 255; fi
    cat "$D/home" ;;
  "dumpsys role")
    printf '      {\n        name=android.app.role.HOME\n        holders=%s\n      }\n' "$(cat "$D/home")" ;;
  "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
    echo "priority=0 preferredOrder=0 match=0x0 specificIndex=-1 isDefault=true"
    if [[ -f "$D/stubborn" ]]; then echo "$(cat "$D/stubborn")/.Home"; else echo "$(cat "$D/home")/.MainActivity"; fi ;;
  "settings get secure enabled_accessibility_services") cat "$D/a11y" 2>/dev/null || echo null ;;
  "settings put secure enabled_accessibility_services "*) v="${!#}"; v="${v#\'}"; echo "${v%\'}" > "$D/a11y"; echo "a11y $(cat "$D/a11y")" >> "$D/log" ;;
  "settings delete secure enabled_accessibility_services") rm -f "$D/a11y"; echo "a11y deleted" >> "$D/log" ;;
  "settings put secure accessibility_enabled 1") echo "a11y enabled" >> "$D/log" ;;
  "cmd role add-role-holder --user 0 android.app.role.HOME "*) p="${!#}"; echo "$p" > "$D/home"; echo "home $p" >> "$D/log" ;;
  "dumpsys wifi") echo "  ID: 0 SSID: \"Home\" cname=$(cat "$D/wifi_owner") ..." ;;
  "am start "*) echo "Starting: Intent" ;;
  "cat /data/local/tmp/foyer.state")
    if [[ -f "$D/tv_state" ]]; then cat "$D/tv_state"; else echo "cat: /data/local/tmp/foyer.state: No such file or directory"; exit 1; fi ;;
  "rm -f /data/local/tmp/foyer.state") rm -f "$D/tv_state"; echo "rm tv_state" >> "$D/log" ;;
  "appops set "*) shift 2; echo "appops $*" >> "$D/log" ;;
  *) echo "fake adb: unsupported shell $*" >&2; exit 1 ;;
esac
