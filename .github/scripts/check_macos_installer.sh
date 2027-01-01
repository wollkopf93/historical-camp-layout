#!/usr/bin/env bash
# Copies the app out of the .dmg, checks its processor type and signature, starts it and waits for its window.
# Usage: check_macos_installer.sh <file.dmg> <arm64|x64> <output folder>
# APP_NAME names an app other than Lagerplaner.
set -euo pipefail

dmg=$1
arch=$2
out=$3
name=${APP_NAME:-Lagerplaner}
mkdir -p "$out"

mount=$(mktemp -d)
hdiutil attach "$dmg" -nobrowse -readonly -mountpoint "$mount"
cp -R "$mount/$name.app" /Applications/
hdiutil detach "$mount"

app=/Applications/$name.app
binary=$app/Contents/MacOS/$name
lipo -archs "$binary" | grep -qx "${arch/x64/x86_64}"

# Apple silicon refuses to run code without at least an ad-hoc signature.
codesign --verify --deep --strict --verbose=2 "$app"
codesign -dv "$app"
# Expected to be rejected as long as the app is not notarized; logged so the README's advice can be checked.
spctl --assess --type execute --verbose=4 "$app" || true

"$binary" > "$out/app.log" 2>&1 &
pid=$!
# Lists on-screen windows; this needs no screen recording permission.
cat > "$out/windows.swift" <<'SWIFT'
import CoreGraphics
import Foundation
let pid = Int(CommandLine.arguments[1])!
let windows = CGWindowListCopyWindowInfo([.optionOnScreenOnly], kCGNullWindowID) as! [[String: Any]]
let sizes = windows
    .filter { $0[kCGWindowOwnerPID as String] as? Int == pid && $0[kCGWindowLayer as String] as? Int == 0 }
    .compactMap { $0[kCGWindowBounds as String] as? [String: Any] }
print(sizes)
exit(sizes.isEmpty ? 1 : 0)
SWIFT
swiftc "$out/windows.swift" -o "$out/windows"

for _ in $(seq 60); do
    kill -0 "$pid" || { cat "$out/app.log"; echo "The app quit before showing a window"; exit 1; }
    "$out/windows" "$pid" && break
    sleep 1
done
"$out/windows" "$pid" || { cat "$out/app.log"; echo "No window"; exit 1; }
sleep 10
screencapture -x "$out/screenshot.png" || true
cat "$out/app.log"
kill -0 "$pid" || { echo "The app quit after showing its window"; exit 1; }
