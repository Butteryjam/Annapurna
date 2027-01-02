# Building Annapurna for F-Droid (Tracker Free FOSS Build)

Annapurna supports a pure open source, zero tracker build that completely excludes all proprietary Google ML Kit dependencies (`com.google.mlkit:translate`, `com.google.mlkit:language-id`, and `com.google.mlkit:text-recognition`).

## Changes Made for Reproducible FOSS Builds

1. Removed `org.gradle.toolchains.foojay-resolver-convention` from `settings.gradle.kts` so Gradle never attempts to download a JDK automatically.
2. Moved the two ML Kit backed classes into `app/src/full/java/com/example/annapurna/` and added tracker free equivalents in `app/src/foss/java/com/example/annapurna/`.
3. Guarded all three ML Kit dependencies behind the `-Pfoss=true` Gradle property in `app/build.gradle.kts` and exposed `BuildConfig.IS_FOSS_BUILD`.

## Local Build Command

```bash
./gradlew :app:assembleRelease -Pfoss=true
```

## Verify Zero ML Kit Dependencies in FOSS Graph

```bash
./gradlew :app:dependencies --configuration releaseRuntimeClasspath -Pfoss=true | grep -i mlkit
```

The command above produces no output when building with `-Pfoss=true`.

## F-Droid Metadata Recipe Snippet

```yaml
Builds:
  - versionName: 2.18.0
    versionCode: 36
    commit: v2.18.0
    subdir: app
    gradle:
      - yes
    gradleprops:
      - foss=true
```

Every core Annapurna feature works identically in the FOSS build: recipe vault, meal planner, grocery and pantry lists, timers, TTS cooking assistant, backups, local photos/videos, link importing, and all 6 app languages. Only optional ML Kit metadata translation and receipt photo OCR are omitted; plain text bill import remains fully available.
