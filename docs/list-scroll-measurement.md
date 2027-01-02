# Recipe list: scrolling with a large library

Measurements for the recipe list with 500 saved recipes, each with its own
thumbnail, and how to repeat them.

## Reproducing

Use an emulator image without Play Store (the scripts need `adb root`), and a
release build; a debug build is not representative.

```sh
./gradlew :app:assembleRelease
# Release APKs are unsigned without a keystore; sign one with the debug key.
$ANDROID_HOME/build-tools/36.0.0/apksigner sign --ks ~/.android/debug.keystore \
    --ks-pass pass:android --out /tmp/annapurna.apk \
    app/build/outputs/apk/release/app-x86_64-release-unsigned.apk
adb install -r /tmp/annapurna.apk
adb shell am start -n io.github.shashanks1011.annapurna/com.example.annapurna.MainActivity
python3 scripts/seed_large_library.py            # needs Pillow; REPLACES all recipes
adb shell cmd package compile -m speed -f io.github.shashanks1011.annapurna
scripts/measure-list-scroll.sh 7 30              # 7 runs of 30 swipes
```

The seeded thumbnails are 1280x720 JPEGs filled with noise, which is close to a
worst case for decoding. They are local files, so network speed plays no part.

## Results

Commit `7299d83`, release build, 500 recipes, 30 swipes per run, Glide disk cache
cleared before each run.

Device: Android 15 (API 35) `default` x86_64 system image in Android Emulator
37.3.10, 1080x2400, 420 dpi, 60 Hz, 4 cores, 2 GB RAM, host GPU. Host: AMD
Ryzen 5 5600H, 7 GB RAM, Linux. The host was busy with other work (1-minute load
average between 4 and 10), so frame times vary between runs.

| Run | Frames | Janky frames | p50 | p90 | p95 | p99 |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 1276 | 0.08% | 19 ms | 21 ms | 21 ms | 24 ms |
| 2 | 1294 | 0.39% | 21 ms | 23 ms | 25 ms | 32 ms |
| 3 | 1275 | 0.08% | 16 ms | 16 ms | 16 ms | 16 ms |
| 4 | 1280 | 1.41% | 20 ms | 31 ms | 34 ms | 48 ms |
| 5 | 1275 | 0.16% | 19 ms | 22 ms | 23 ms | 27 ms |
| 6 | 1185 | 2.53% | 16 ms | 32 ms | 38 ms | 65 ms |
| 7 | 1286 | 2.02% | 26 ms | 34 ms | 36 ms | 48 ms |
| Median | 1276 | 0.39% | 19 ms | 23 ms | 25 ms | 32 ms |

Image loading, in a separate pass with Glide logging on: 332 new loads, no memory
cache hits (the pass only scrolls downwards over recipes not yet seen), decode
time median 9.1 ms and p95 19.4 ms per image, on Glide's background threads.

## Where the time goes

From a system trace (`atrace gfx view`) and a `simpleperf` profile of the same
scroll:

| Main thread section | Count | Median | p95 | Max |
| --- | --- | --- | --- | --- |
| `RV onBindViewHolder` | 326 | 0.60 ms | 1.23 ms | 1.71 ms |
| `RV onCreateViewHolder` | 4 | 1.29 ms | 2.77 ms | 2.77 ms |
| `RV Scroll` | 1150 | 0.14 ms | 1.44 ms | 4.45 ms |

Share of the app's CPU samples: RenderThread 41%, Glide decoding 32%, main thread
21%, of which `onBindViewHolder` is 2.8% of the process.

## Conclusion

No app code was changed. Median jank is 0.39% of frames, views are recycled after
the first screen, binding a row takes under 2 ms of a 16.7 ms frame, and images
are decoded off the main thread at the 320x320 size the row asks for. None of
these is a clear bottleneck, and a smaller saving would be lost in the variation
between runs.

Inside `onBindViewHolder`, the larger items are building two placeholder drawables
per bind, formatting strings, and compiling the line-splitting regex. They would
be the places to look if a slower device shows binding as a cost.

Not covered: a physical or low-end device, the compact and tablet layouts,
scrolling back over already cached images, and thumbnails loaded from the
network. Emulator frame times are not a substitute for a device measurement.
