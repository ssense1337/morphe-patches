#!/usr/bin/env bash
# Stage Astral's loader, native library, assets, and license for the patch bundle.
# Usage: bash scripts/fetch-astral.sh [path/to/astral.apks]
set -euo pipefail

root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
dir="$root/patches/src/main/resources/astral"
version=0.14.0
revision=6a0c7b126aec1ae5f24aad2701bc1052e3bacdf6
archive_sha=8afe10a0d79b309297d178661716066de228f0183b3de02d2fa515a36063da21
license_sha=8d56b405468aad11f87ab5763f901e276e08d9646ff5c8481b1762b6b789e9ed

if (( $# > 1 )); then
    echo 'Usage: bash scripts/fetch-astral.sh [path/to/astral.apks]' >&2
    exit 2
fi

work="$(mktemp -d)"
trap 'rm -rf -- "$work"' EXIT
archive="${1:-$work/astral.apks}"
if (( $# == 0 )); then
    curl -fsSL "https://github.com/astral-app/astral/releases/download/v$version/astral.apks" -o "$archive"
fi
printf '%s  %s\n' "$archive_sha" "$archive" | sha256sum --check --status || {
    echo "Wrong SHA-256 for Astral $version archive." >&2
    exit 1
}

unzip -p "$archive" base.apk > "$work/base.apk"
# Enumerate exact entries: unzip implementations differ on whether * matches a slash.
entries=$(unzip -Z1 "$work/base.apk")
assets=()
while IFS= read -r entry; do
    entry=${entry%$'\r'}
    case "$entry" in
        */) ;;
        assets/astral/*) assets+=("$entry") ;;
    esac
done <<< "$entries"
if (( ${#assets[@]} == 0 )); then
    echo "No Astral assets found in base.apk." >&2
    exit 1
fi
unzip -q "$work/base.apk" classes.dex 'lib/arm64-v8a/libastral.so' "${assets[@]}" -d "$work/resources"
mv "$work/resources/classes.dex" "$work/resources/loader.dex"
curl -fsSL "https://raw.githubusercontent.com/astral-app/astral/$revision/LICENSE" -o "$work/resources/LICENSE"
printf '%s  %s\n' "$license_sha" "$work/resources/LICENSE" | sha256sum --check --status || {
    echo "Wrong SHA-256 for Astral's license." >&2
    exit 1
}
cat > "$work/resources/SOURCE.txt" <<EOF
Astral $version (GNU Affero General Public License v3; see LICENSE)
Release: https://github.com/astral-app/astral/releases/tag/v$version
Corresponding upstream source: https://github.com/astral-app/astral/archive/$revision.tar.gz
Upstream build instructions: https://github.com/astral-app/astral/tree/$revision
EOF

# Replace staged files only after download, extraction, and verification succeed.
rm -rf -- "$dir"
mkdir -p "$dir"
cp -R "$work/resources/." "$dir/"
printf 'Staged verified Astral %s resources.\n' "$version"
