#!/usr/bin/env bash
# Measure recipe list scrolling on a connected emulator or device.
#
# Usage: scripts/measure-list-scroll.sh [runs] [swipes]
#
# Install a release build and seed it first (scripts/seed_large_library.py).
# Every run clears Glide's disk cache (needs `adb root`), starts the app, flings
# down the list and reports the frame statistics from `dumpsys gfxinfo`. One
# extra pass then turns on Glide's logging to report image loading; it is kept
# separate because that logging costs main-thread time and distorts frame stats.
# Compare medians over several runs on an idle machine.
set -euo pipefail

RUNS="${1:-5}"
SWIPES="${2:-30}"
PACKAGE="io.github.shashanks1011.annapurna"
ACTIVITY="com.example.annapurna.MainActivity"

adb root >/dev/null
adb wait-for-device
read -r width height < <(adb shell wm size | awk -F'[ x]+' 'END {print $3, $4}' | tr -d '\r')
x=$((width / 2))

logging() {
    adb shell setprop log.tag.Engine "$1"
    adb shell setprop log.tag.DecodeJob "$1"
}
trap 'logging INFO' EXIT

scroll() {
    adb shell am force-stop "$PACKAGE"
    adb shell rm -rf "/data/data/$PACKAGE/cache"
    adb shell am start -W -n "$PACKAGE/$ACTIVITY" >/dev/null
    sleep 8
    adb logcat -c
    adb shell dumpsys gfxinfo "$PACKAGE" reset >/dev/null
    for _ in $(seq 1 "$SWIPES"); do
        adb shell input swipe "$x" $((height * 3 / 4)) "$x" $((height / 4)) 150
        sleep 0.5
    done
    sleep 2
}

logging INFO
echo "run frames janky_pct p50_ms p90_ms p95_ms p99_ms"
for run in $(seq 1 "$RUNS"); do
    scroll
    stats="$(adb shell dumpsys gfxinfo "$PACKAGE" | tr -d '\r')"
    field() { printf '%s\n' "$stats" | awk -F': ' -v key="$1" '$1 == key {print $2; exit}'; }
    frames="$(field 'Total frames rendered')"
    janky="$(field 'Janky frames' | sed -E 's/.*\(([0-9.]+)%\).*/\1/')"
    echo "$run $frames $janky $(field '50th percentile' | tr -d ms) $(field '90th percentile' | tr -d ms)" \
        "$(field '95th percentile' | tr -d ms) $(field '99th percentile' | tr -d ms)"
done

adb logcat -G 16M
logging VERBOSE
scroll
log="$(adb logcat -d -s Engine:V DecodeJob:V | tr -d '\r')"
echo "new image loads: $(grep -c 'Started new load' <<<"$log" || true)"
echo "memory cache hits: $(grep -cE 'Loaded resource from (active resources|cache)' <<<"$log" || true)"
sed -nE 's/.*Decoded result .* in ([0-9.]+), load key.*/\1/p' <<<"$log" | sort -n |
    awk '{v[NR] = $1} END {if (NR) printf "decode ms over %d images: median %.1f, p95 %.1f\n", NR, v[int((NR + 1) / 2)], v[int(NR * 0.95)]}'
