#!/usr/bin/env bash
# Build, check and (with --publish) publish a Foyer release.
#
#   tools/release.sh              build and check only; the APKs land in build/release/
#   tools/release.sh --publish    also tag v<version> here and create the GitHub release
#
# The code repo is private; APKs are published to a public, releases-only repo, so a stable
# link always serves the newest APK (used by the Downloader app and the README):
#   https://github.com/pedrograu/foyer-releases/releases/latest/download/foyer.apk
#
# Needs JAVA_HOME and ANDROID_HOME for Gradle, and gh signed in for --publish. The release
# key must be set up (see docs/RELEASE-PLAN.md, step 1): a debug-signed APK is refused.
set -euo pipefail

RELEASE_REPO="${FOYER_RELEASE_REPO:-pedrograu/foyer-releases}"
# SHA-256 of the release key's certificate. Published in the README; never changes.
CERT_SHA256="dba7a2b0ae8ed0336320aa8aecc9d57d5f628a26084b4e9ffcb71d992551c54e"

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/build/release"
cd "$ROOT"

say()  { printf '%s\n' "$*"; }
ok()   { printf '  \033[32m✓\033[0m %s\n' "$*"; }
die()  { printf '\033[31mError:\033[0m %s\n' "$*" >&2; exit 1; }

publish=false
case "${1:-}" in
  --publish) publish=true ;;
  "") ;;
  *) die "Usage: $0 [--publish]" ;;
esac

# ---------- version ----------
gradle_value() { sed -nE "s/^ *$1 = \"?([^\"]+)\"?\$/\1/p" app/build.gradle.kts | head -1; }
version="$(gradle_value versionName)"
code="$(gradle_value versionCode)"
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || die "versionName '$version' isn't x.y.z."
[[ "$code" =~ ^[0-9]+$ ]] || die "versionCode '$code' isn't a number."
tag="v$version"
say "Foyer $version (versionCode $code)"

# ---------- repo state ----------
[[ "$(git rev-parse --abbrev-ref HEAD)" == main ]] || die "Release from main."
[[ -z "$(git status --porcelain)" ]] || die "Uncommitted changes; commit or stash them first."
if $publish; then
  git fetch -q origin main
  [[ "$(git rev-parse HEAD)" == "$(git rev-parse origin/main)" ]] || die "main isn't the same as origin/main; push or pull first."
  ! git rev-parse -q --verify "refs/tags/$tag" >/dev/null || die "Tag $tag already exists: bump versionName and versionCode."
  ! git ls-remote --exit-code --tags origin "$tag" >/dev/null 2>&1 || die "Tag $tag already exists on origin."
  gh auth status >/dev/null 2>&1 || die "gh isn't signed in (gh auth login)."
  ! gh release view "$tag" --repo "$RELEASE_REPO" >/dev/null 2>&1 || die "Release $tag already exists in $RELEASE_REPO."
  latest="$(gh release view --repo "$RELEASE_REPO" --json tagName -q .tagName 2>/dev/null || true)"
  if [[ -n "$latest" ]]; then
    newest="$(printf '%s\n%s\n' "${latest#v}" "$version" | sort -V | tail -1)"
    [[ "$newest" == "$version" && "${latest#v}" != "$version" ]] || die "$version isn't newer than the latest release ($latest)."
  fi
  ok "Version $version is new"
fi

# ---------- build and test ----------
say "Running tests and building the release APK…"
./gradlew -q testDebugUnitTest assembleRelease
ok "App tests passed"
tools/test/run.sh >/dev/null || die "tools/test/run.sh failed; run it to see why."
ok "foyer.sh tests passed"

apk="app/build/outputs/apk/release/app-release.apk"
[[ -f "$apk" ]] || die "No APK at $apk."

# ---------- signature ----------
[[ -n "${ANDROID_HOME:-}" ]] || die "ANDROID_HOME isn't set."
apksigner="$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1)"
[[ -x "$apksigner" ]] || die "apksigner not found in \$ANDROID_HOME/build-tools."
certs="$("$apksigner" verify --print-certs "$apk")" || die "apksigner rejected the APK."
signers="$(grep -c '^Signer #[0-9]* certificate SHA-256' <<<"$certs" || true)"
actual="$(sed -nE 's/^Signer #1 certificate SHA-256 digest: ([0-9a-f]+)$/\1/p' <<<"$certs")"
[[ "$signers" == 1 && "$actual" == "$CERT_SHA256" ]] \
  || die "The APK isn't signed with the release key (got ${actual:-none}). Is the release key set up?"
ok "Signed with the release key"

# ---------- outputs ----------
rm -rf "$OUT"; mkdir -p "$OUT"
cp "$apk" "$OUT/foyer-$version.apk"
cp "$apk" "$OUT/foyer.apk"
(cd "$OUT" && shasum -a 256 "foyer-$version.apk" foyer.apk > SHA256SUMS)
ok "Wrote build/release/: foyer-$version.apk, foyer.apk, SHA256SUMS"

if ! $publish; then
  say "Checked only. Publish with: $0 --publish"
  exit 0
fi

# ---------- publish ----------
notes="Foyer $version.

Install with tools/foyer.sh, or on the TV with the Downloader app (see the README).
Certificate SHA-256: $CERT_SHA256"
git tag -a "$tag" -m "Foyer $version"
git push -q origin "$tag"
ok "Tagged $tag"
gh release create "$tag" --repo "$RELEASE_REPO" --title "Foyer $version" --notes "$notes" \
  "$OUT/foyer-$version.apk" "$OUT/foyer.apk" "$OUT/SHA256SUMS" >/dev/null
ok "Published https://github.com/$RELEASE_REPO/releases/tag/$tag"
say "Latest APK: https://github.com/$RELEASE_REPO/releases/latest/download/foyer.apk"
