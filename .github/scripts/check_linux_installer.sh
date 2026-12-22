#!/usr/bin/env bash
# Installs the .deb on a bare Debian or Ubuntu, starts the app on a virtual screen and waits for its window.
# Usage: check_linux_installer.sh <file.deb> <output folder>
set -euo pipefail

deb=$(realpath "$1")
mkdir -p "$2"
out=$(realpath "$2")

export DEBIAN_FRONTEND=noninteractive
dpkg-deb --info "$deb"
apt-get update -q
# Every Ubuntu and Debian desktop has these menu folders; a bare image does not, and the menu entry needs them.
apt-get install -y -q --no-install-recommends gnome-menus
apt-get install -y -q "$deb"
apt-get install -y -q xvfb xdotool imagemagick

ls /usr/share/applications | grep -i lagerplaner

export DISPLAY=:99
Xvfb "$DISPLAY" -screen 0 1920x1200x24 &
sleep 2
/opt/lagerplaner/bin/Lagerplaner > "$out/app.log" 2>&1 &
app=$!

for _ in $(seq 60); do
    kill -0 "$app" || { cat "$out/app.log"; echo "The app quit before showing a window"; exit 1; }
    xdotool search --onlyvisible --name '^Lagerplaner$' && break
    sleep 1
done
xdotool search --onlyvisible --name '^Lagerplaner$' > /dev/null || { cat "$out/app.log"; echo "No window"; exit 1; }
sleep 10
import -window root "$out/screenshot.png"
cat "$out/app.log"
kill -0 "$app" || { echo "The app quit after showing its window"; exit 1; }
