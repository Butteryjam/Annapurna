# Fastlane Execution Guide

How to run Annapurna's Fastlane lanes on your machine and in GitHub Actions. The lanes are defined in [fastlane/Fastfile](../fastlane/Fastfile). Run every command from the repository root.

## Lanes

| Lane | What it does | Needs |
| --- | --- | --- |
| `test` | Runs unit tests and creates a JaCoCo coverage report | JDK, Android SDK |
| `screenshots` | Captures app screenshots with screengrab | JDK, Android SDK, emulator |
| `deploy_internal` | Uploads a release bundle to the Play Store internal track | Signing key and Play service account (maintainers only) |

## Setup

1. Install JDK 17 and Android SDK Platform 37. See the [Developer Setup Guide](developer_setup.md).
2. Install Ruby (CI uses 3.2) and Bundler (`gem install bundler`).
3. Install Fastlane and list the lanes:

   ```bash
   bundle install
   bundle exec fastlane lanes
   ```

Commands in this guide use macOS and Linux shell syntax. On Windows, use Git Bash.

## Run locally

### Tests

```bash
bundle exec fastlane test
```

The HTML report is written to `app/build/reports/jacoco/testDebugUnitTestCoverage/html/index.html`.

### Screenshots

1. Start one clean emulator with the language set to English (United States). CI uses a Pixel 6 profile on API 26 and API 35.
2. Build the app and test APKs. The flag makes Gradle produce `app-debug.apk`, the file the lane expects.

   ```bash
   ./gradlew assembleDebug assembleDebugAndroidTest -PdisableAbiSplits=true
   ```

3. Run the lane:

   ```bash
   bundle exec fastlane screenshots
   ```

The lane captures one screen, `01_home`. On a phone emulator it is saved in:

```text
fastlane/metadata/android/en-US/images/phoneScreenshots/en-US/images/phoneScreenshots/
```

To prepare the full store set, follow the [screenshot checklist](fastlane-screenshot-checklist.md).

### Internal deployment

This lane is for maintainers. It releases the build to internal testers and also uploads the store text and changelogs in `fastlane/metadata/android/`. It does not upload images or screenshots.

1. Increase `versionCode` in `app/build.gradle.kts` if the current one has already been uploaded.
2. Set the signing values:

   ```bash
   export ANNAPURNA_KEYSTORE_PATH=/absolute/path/to/release.jks
   export ANNAPURNA_KEYSTORE_PASSWORD=...
   export ANNAPURNA_KEY_ALIAS=...
   export ANNAPURNA_KEY_PASSWORD=...
   ```

3. Build the release bundle. The lane does not build it.

   ```bash
   ./gradlew bundleRelease -PdisableAbiSplits=true
   ```

4. Provide the Play service account key and run the lane:

   ```bash
   export SUPPLY_JSON_KEY=/absolute/path/to/play-service-account.json
   bundle exec fastlane deploy_internal
   ```

Never commit the keystore, its passwords or the service account key.

## Run in CI

| Lane | Workflow | Trigger |
| --- | --- | --- |
| `test` | None. [android.yml](../.github/workflows/android.yml) runs the same Gradle task directly | Push or pull request |
| `screenshots` | [screenshots.yml](../.github/workflows/screenshots.yml) | Manual |
| `deploy_internal` | [deploy.yml](../.github/workflows/deploy.yml) | `v*` tag or manual |

To start a manual run (needs write access):

1. Open the **Actions** tab and choose the workflow.
2. Select **Run workflow**.
3. For screenshots, download the results from **Artifacts** on the run page.

`deploy.yml` reads these repository secrets: `ANNAPURNA_KEYSTORE_BASE64`, `ANNAPURNA_KEYSTORE_PASSWORD`, `ANNAPURNA_KEY_ALIAS`, `ANNAPURNA_KEY_PASSWORD` and `PLAY_STORE_JSON_KEY`. Without `PLAY_STORE_JSON_KEY` it skips the upload and still passes, so a green run does not always mean a build was published.

## Known issues

These were found by reading the configuration, not by running the lanes.

- **`screenshots.yml` does not build `app-debug.apk`.** It builds with ABI splits enabled, so the lane cannot find the APK. The local steps above avoid this.
- **The `screenshots` output folder is nested.** The lane's `output_directory` already contains the locale and device folders, and screengrab adds them again.
- **`deploy.yml` does not install Fastlane.** It sets `bundler-cache: false` and never runs `bundle install`, so `bundle exec fastlane` fails.
- **`deploy.yml` does not sign the bundle.** It saves the keystore as `app/release.keystore`, but Gradle looks for `release.keystore` in the repository root.

## Troubleshooting

| What you see | What to do |
| --- | --- |
| `bundler: command not found: fastlane` | Run `bundle install` |
| `Could not find APK file at path` | Rebuild with `-PdisableAbiSplits=true` |
| `There are no connected and authorized devices or emulators` | Start an emulator and check `adb devices` |
| `App APK could not be installed` | Uninstall any existing Annapurna app from the emulator; it may be signed with a different key |
| Play Store rejects an unsigned bundle | Check all four signing values, then rebuild |
| Play Store says the version code is already used | Increase `versionCode` and rebuild |