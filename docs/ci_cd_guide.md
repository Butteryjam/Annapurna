# CI/CD and Release Workflow Guide

This guide is for first-time contributors. It explains what runs automatically when you open a pull request, how to run the same checks yourself, and how releases happen. For contribution rules, read [CONTRIBUTING.md](../CONTRIBUTING.md). For machine setup, read the [Developer Setup Guide](developer_setup.md).

## Contents

- [Key terms](#key-terms)
- [Prerequisites](#prerequisites)
- [The four workflows](#the-four-workflows)
- [Audit scripts and quality checks](#audit-scripts-and-quality-checks)
- [Your first pull request](#your-first-pull-request)
- [Reading GitHub Actions results](#reading-github-actions-results)
- [How a release works](#how-a-release-works)
- [GitHub Pages deployment](#github-pages-deployment)
- [Troubleshooting](#troubleshooting)
- [Quick reference](#quick-reference)

## Key terms

- **CI (Continuous Integration):** automatically building and testing code when it changes.
- **CD (Continuous Delivery or Deployment):** automatically packaging and publishing it.
- **Workflow:** a YAML file in `.github/workflows/` that tells GitHub Actions what to run. A workflow contains **jobs**, and a job contains **steps**.
- **Runner:** the temporary GitHub machine that runs a job.

## Prerequisites

| Requirement | Notes |
| --- | --- |
| [Git](https://git-scm.com/downloads) | To fork, branch and push. |
| [Android Studio](https://developer.android.com/studio) | Koala or newer. |
| JDK 17 or newer | CI uses Temurin 17. |
| Android SDK Platform 37 | `compileSdk` and `targetSdk` are 37; `minSdk` is 24. |
| [Python](https://www.python.org/downloads/) 3 | For the scripts in `scripts/`. |
| Emulator or device | Only for instrumented tests (tests that run on Android). |

You do not need to install Gradle. Use the included wrapper: `./gradlew` on macOS and Linux, `gradlew.bat` on Windows. Where this guide says `python`, use `python3` if that is the command on your system.

## The four workflows

| Workflow file | Runs on | What it does | Do you need to act? |
| --- | --- | --- | --- |
| [android.yml](../.github/workflows/android.yml) | Pushes and pull requests to `main` or `master` | Tests, lint, builds | Fix failures |
| [pr-quality.yml](../.github/workflows/pr-quality.yml) | Same, plus manual runs | Repository hygiene checks | Fix failures |
| [release.yml](../.github/workflows/release.yml) | Pushing a `v*` tag | Publishes a GitHub release | Maintainers only |
| [pages.yml](../.github/workflows/pages.yml) | Pushing a `v*` tag, or manual runs | Publishes the `docs/` site | Maintainers only |

The default branch is `master`. A `v*` tag is any tag starting with `v`, such as `v2.18.0`.

The PR Quality audit suite (`scripts/run_all_audits.py`) runs `check_markdown_links.py` and the other repository audits on pushes and pull requests.

### Android CI / Build & Test (android.yml)

A newer run on the same pull request cancels the older one. The workflow only has permission to read the repository.

**Job 1: Build & Unit Tests (JDK 17)**

1. Check out the code and set up Java.
2. Check translations: `python3 scripts/check_translations.py`
3. Run unit tests with a coverage gate (at least 75% of code must be exercised): `./gradlew testDebugUnitTest testDebugUnitTestCoverage testDebugUnitTestCoverageVerification`
4. Upload the coverage report, kept for 14 days.
5. Run Android Lint, a static code checker: `./gradlew lintDebug`
6. Build the app: `./gradlew assembleDebug assembleRelease`

**Job 2: Instrumented Tests** runs at the same time, on emulators for Android API levels 26 and 35, with a 20 minute limit each. It runs `./gradlew connectedDebugAndroidTest`. One API level failing does not stop the other. Test reports are uploaded only on failure and kept for 7 days.

**Success:** each job shows a green check. **Failure:** the job shows a red cross, and later steps in that job are skipped.

### PR Quality & Hygiene (pr-quality.yml)

It has two jobs.

**Gradle Wrapper & Dependency Review**

- Checks that the Gradle wrapper file is genuine.
- On pull requests, fails if a new or changed dependency has a vulnerability rated high or worse.

**Schema, Version & Hygiene Checks**

- The database version in `AppDatabase.java` has a matching schema file in `app/schemas/`.
- The version in `CITATION.cff` matches `versionName` in `app/build.gradle.kts`.
- No emojis in app code, resources, `docs/`, store metadata, `.github/`, or any Markdown or YAML file.
- No `.jks`, `.keystore` or `keystore.properties` files are committed (these hold signing secrets).
- Runs `scripts/check_translations.py`, then `scripts/run_all_audits.py`.

**Success:** both jobs pass. **Failure:** the log names the problem, often in a line marked `error`.

The release and Pages workflows are explained [further down](#how-a-release-works).

## Audit scripts and quality checks

### Before you run the full audit suite

`python scripts/run_all_audits.py` is what CI runs, but it also changes things on your computer:

- It **installs a Git pre-commit hook** at `.git/hooks/pre-commit`, so every later commit runs the whole suite. The hook calls `python`, or `python3` if `python` is missing. To remove it, delete that file (running the suite again reinstalls it).
- It rewrites `NOTICE` and `docs/sample_stress_vault.json`. Run `git status` afterwards and do not commit changes you did not intend.
- It can install an APK on a connected Android device, if `release-assets/Annapurna-v2.17.1.apk` exists. Disconnect devices if you do not want this.

### A passing suite is not a full guarantee

Many scripts print a warning or "FAILED" but still exit successfully, so the suite counts them as passed. **Read the output.** The scripts that deliberately fail the suite are:

| Script | Fails when | Fix |
| --- | --- | --- |
| [check_translations.py](../scripts/check_translations.py) | Hindi, Marathi, Gujarati, Tamil or Bengali is missing a string or plural from English, or a string's placeholders such as `%1$s` differ | Add or correct the listed keys |
| [audit_apk_size_breakdown.py](../scripts/audit_apk_size_breakdown.py) | A built per-processor APK is larger than 40 MB (it checks `release-assets/`, or the build output if that folder is absent) | Reduce the app size |
| [bump_version_code.py](../scripts/bump_version_code.py) | Version values are missing or `versionName` differs from `CITATION.cff` (despite its name, it changes nothing) | Make the two versions match |

Any script can also fail if it crashes, for example when a file it reads has been moved.

Run one script on its own like this:

```bash
python scripts/check_translations.py
```

### The other scripts in the suite

All are in [`scripts/`](../scripts) and run the same way. These report only; most are simple text searches, not real tests of app behaviour.

| Area | Scripts (`.py`) | What they look at |
| --- | --- | --- |
| Strings | `validate_format_specifiers`, `check_string_encoding` | Placeholders and XML validity in the six languages |
| Layouts and graphics | `validate_vector_tints`, `audit_accessibility_targets`, `check_accessibility_focus_order`, `profile_ui_rendering_jank`, `check_vector_asset_size` | Icon colours and size, layout depth, element counts |
| Themes | `check_material3_color_contrast`, `check_dark_mode_token_parity` | Light and dark colour files (no contrast is calculated) |
| Database and backup | `verify_room_migration_diff`, `profile_room_dao_queries`, `check_sqlite_vacuum_fragmentation`, `test_backup_roundtrip`, `check_backup_compression`, `check_vault_search_index` | Schema version, queries, backup and search code |
| Manifest and links | `check_intent_action_export`, `check_manifest_permissions`, `check_deep_link_routes`, `check_activity_intent_safety` | App permissions, exported components, incoming links |
| Code patterns | `check_livedata_observer_memory`, `check_exoplayer_cleanup`, `check_app_startup_latency`, `check_uncaught_exception_handler`, `check_unsaved_changes_dialogs`, `profile_adapter_viewholders`, `check_shared_pref_keys`, `check_glide_cache_caps`, `check_media_storage_quota` | Expected keywords in particular Java files |
| Features | `test_import_parsers`, `test_web_importer_user_agent`, `check_tts_voice_parameters`, `check_widget_refresh_cycle`, `check_macro_balance_thresholds`, `check_grocery_auto_purge`, `check_wear_companion_sync` | Keywords for import, speech, widget, nutrition, grocery and watch code |
| Build | `check_target_sdk_version`, `check_dependency_updates`, `verify_dependency_lockfile`, `audit_proguard_keep_rules`, `check_unit_test_duration` | SDK levels, dependency list, shrinking rules, test count |
| Docs and store | `check_markdown_links`, `check_fastlane_metadata`, `run_fastlane_screengrab` | Relative file links, store text length, screenshot setup |
| Generators and tools | `generate_license_attribution`, `generate_sample_recipe_vault`, `install_git_hooks`, `sideload_to_connected_device` | The side effects described above |

## Your first pull request

1. Claim an issue as described in [CONTRIBUTING.md](../CONTRIBUTING.md#claiming-an-issue), and wait for confirmation.
2. Fork the repository on GitHub with the **Fork** button.
3. Clone your fork and add the original repository as `upstream`:

   ```bash
   git clone https://github.com/<your-username>/Annapurna.git
   cd Annapurna
   git remote add upstream https://github.com/ShashankS1011/Annapurna.git
   ```

4. Create a branch from the latest code:

   ```bash
   git fetch upstream
   git switch -c my-change upstream/master
   ```

5. Make your changes. Add new visible text to all six `strings.xml` files (English, Hindi, Marathi, Gujarati, Tamil, Bengali). The pull request template lists only three, but the translation check requires all six.
6. Run the checks. For documentation-only changes:

   ```bash
   python scripts/check_markdown_links.py
   python scripts/check_translations.py
   ```

   For code changes:

   ```bash
   ./gradlew testDebugUnitTest testDebugUnitTestCoverage testDebugUnitTestCoverageVerification
   ./gradlew lintDebug
   ./gradlew assembleDebug assembleRelease
   python scripts/run_all_audits.py
   ```

   With an emulator running, you can also run `./gradlew connectedDebugAndroidTest`.
7. Commit and push:

   ```bash
   git add <files-you-changed>
   git commit -m "Describe your change"
   git push -u origin my-change
   ```

8. Open a pull request against `master`, complete the template, and write `Closes #123` with your issue number.
9. Check the results at the bottom of the pull request. GitHub may wait for a maintainer to approve workflows from a first-time contributor.
10. If a check fails or a reviewer asks for changes, commit and push to the same branch. The checks run again.

## Reading GitHub Actions results

1. Open the **Actions** tab of the repository, or select **Details** next to a check on your pull request.
2. Choose the workflow run for your branch.
3. Select the job with a red cross.
4. Expand the failed step. Start at the first error, not the last line.
5. Download reports from **Artifacts** on the run summary page, when available.

To rerun, choose **Re-run jobs** and then **Re-run failed jobs**. This needs write access, so you may not see the button.

If the failure looks unrelated to your change, check whether `master` fails the same way. Then comment on your pull request with the job name, the step name and the error, and ask a maintainer to rerun or advise.

## How a release works

Contributors do not publish releases. A maintainer starts one by pushing a `v*` tag. Merging a pull request does not release anything.

### Before tagging (manual)

1. Update `versionName` and `versionCode` in `app/build.gradle.kts`.
2. Set the same `versionName` in `CITATION.cff`.
3. Make sure these repository secrets exist: `ANNAPURNA_KEYSTORE_BASE64`, `ANNAPURNA_KEYSTORE_PASSWORD`, `ANNAPURNA_KEY_ALIAS`, `ANNAPURNA_KEY_PASSWORD`.
4. Confirm the checks on `master` pass, then push a tag that matches the version, for example `v2.18.0` for version `2.18.0`.

### What release.yml does (automatic)

1. Restores the signing key from the secrets. It stops if any secret is missing.
2. Shows the public certificate fingerprint.
3. Checks translations and runs unit tests with the coverage gate.
4. Runs lint and stops on any error.
5. Builds the release APKs.
6. Renames them, then builds a FOSS version (free and open source, without ML Kit or Play Services).
7. Creates SHA-256 checksums, used to verify downloads.
8. Deletes the temporary signing files.
9. Publishes a GitHub release named `Annapurna <tag>` with generated notes.

It does not run the instrumented tests.

| Released file | For |
| --- | --- |
| `Annapurna.apk` | All supported devices |
| `SHA256SUMS.txt` | Checksums for the APKs |

The `release.yml` and `deploy.yml` workflows each verify the release tag and version consistency before building, so a mismatched tag fails before anything is published.

## GitHub Pages deployment

[pages.yml](../.github/workflows/pages.yml) runs on a `v*` tag, or manually: **Actions**, then **GitHub Pages Landing Site**, then **Run workflow** (needs write access).

It uploads the `docs/` folder as it is, with no build step of its own, and deploys it to the `github-pages` environment. This means a documentation change merged into `master` is not deployed until a tag or manual run.

The public address is not written in the workflow. Find it on the successful run's deploy job. If a run fails, check the failed step and the repository's Pages and environment settings.

## Troubleshooting

| What you see | Likely cause | What to do |
| --- | --- | --- |
| `Missing strings in values-..` | A translation was not added | Add the listed keys, then rerun `check_translations.py` |
| Gradle cannot find the SDK or platform 37 | SDK not installed or located | See [troubleshooting in the setup guide](developer_setup.md#troubleshooting) |
| Dependency download fails | Network problem or wrong dependency version | Read the first error; check `gradle/libs.versions.toml`; retry |
| Coverage verification fails | Coverage is below 75% | Add unit tests for your code |
| `lintDebug` fails | Lint error | Open `app/build/reports/lint-results-debug.html` and fix it |
| Emulator tests fail on one API level | Behaviour differs by Android version, or the emulator was unstable | Download the test report; rerun if unrelated |
| `Disallowed emoji characters` | Emoji or a similar symbol in a checked file | Remove it from the file named |
| `Missing exported Room schema file` | Database version changed without its schema | Build the app and commit the new file in `app/schemas/` |
| `CITATION.cff version ... does not match` | Versions differ | Make them identical |
| Release: `Missing required release signing secret(s)` | Secret not set | Maintainer adds it |
| Release tag guard: tag does not match | Wrong tag or versions not updated | Maintainer corrects the version or tag |
| Pages deployment rejected | Settings or permissions, possibly a rule limiting which tags can deploy | Maintainer checks the `github-pages` environment |

## Quick reference

| Workflow | Purpose | Trigger | Closest local command |
| --- | --- | --- | --- |
| Android CI / Build & Test | Test and build | Push or PR to `main`/`master` | `./gradlew testDebugUnitTest lintDebug assembleDebug` |
| PR Quality & Hygiene | Repository checks | Push or PR to `main`/`master`, manual | `python scripts/run_all_audits.py` |
| Annapurna Release | Publish APKs | `v*` tag | `./gradlew assembleRelease` (build only) |
| GitHub Pages Landing Site | Publish `docs/` | `v*` tag, manual | None |
