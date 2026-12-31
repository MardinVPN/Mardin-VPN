#!/bin/sh
# Build Libbox.xcframework (sing-box core for iOS) from official SagerNet
# sources. MUST run on macOS with Xcode installed — gomobile needs the
# Apple SDKs, so this cannot run on Linux/Windows.
#
# Usage:  ./scripts/build-libbox.sh [sing-box-tag]
# Default tag matches the Android core version used by Mardin.
set -eu

SING_BOX_TAG="${1:-v1.14.7}"
cd "$(dirname "$0")/.."
ROOT="$(pwd)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

if [ "$(uname)" != "Darwin" ]; then
  echo "ERROR: libbox for iOS can only be built on macOS with Xcode." >&2
  exit 1
fi
command -v go >/dev/null || { echo "ERROR: install Go first (brew install go)"; exit 1; }
command -v xcodebuild >/dev/null || { echo "ERROR: install Xcode first"; exit 1; }

echo "==> Installing SagerNet gomobile"
export PATH="$PATH:$(go env GOPATH)/bin"
go install github.com/sagernet/gomobile/cmd/gomobile@latest
go install github.com/sagernet/gomobile/cmd/gobind@latest

echo "==> Cloning sing-box $SING_BOX_TAG"
git clone --depth 1 --branch "$SING_BOX_TAG" \
  https://github.com/SagerNet/sing-box "$WORK/sing-box"
cd "$WORK/sing-box"

# Tags: same feature set as the Android core + clash_api (live speed)
# + with_low_memory (iOS Network Extension ~50 MB limit).
# If a future sing-box renames tags, check `make lib_apple` upstream.
echo "==> gomobile bind (ios + ios simulator) — this takes a while"
gomobile bind -v \
  -target ios,iossimulator \
  -libname=box \
  -trimpath -buildvcs=false \
  -ldflags "-X github.com/sagernet/sing-box/constant.Version=${SING_BOX_TAG#v} -s -w -buildid=" \
  -tags "with_gvisor,with_quic,with_utls,with_clash_api,with_low_memory" \
  ./experimental/libbox

mkdir -p "$ROOT/Frameworks"
rm -rf "$ROOT/Frameworks/Libbox.xcframework"
mv Libbox.xcframework "$ROOT/Frameworks/"
echo "==> Done: Frameworks/Libbox.xcframework"
echo "    Next: xcodegen generate && open Mardin.xcodeproj"
