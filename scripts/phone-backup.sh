#!/usr/bin/env bash
# KANSHO: copy the phone's Kanshō backups + settings to the PC before any install/update.
# Usage: scripts/phone-backup.sh   (needs the phone in `adb devices`)
set -e
export MSYS_NO_PATHCONV=1
dest="$HOME/.kansho/phone-backups/$(date +%Y-%m-%d_%H-%M-%S)"
mkdir -p "$dest"
adb pull /sdcard/kansho/autobackup "$(cygpath -w "$dest" 2>/dev/null || echo "$dest")" >/dev/null
adb pull /sdcard/kansho/mpv-config "$(cygpath -w "$dest" 2>/dev/null || echo "$dest")" >/dev/null 2>&1 || true
n=$(ls "$dest/autobackup" 2>/dev/null | wc -l)
[ "$n" -gt 0 ] || { echo "No Kanshō backups found on the phone; not installing." >&2; exit 1; }
echo "Backed up $n backup file(s) to $dest"
