# Annapurna Automation Tools Reference

This document summarizes all automated auditing, quality verification, and release automation scripts built into the Annapurna repository.

---

## 1. CI/CD & Release Automation Tools

| Script / Workflow | Description |
| :--- | :--- |
| `scripts/generate_release_notes.py` | Parses git commit logs between tags, groups changes by type (`Features`, `Fixes`, `Localization`, `Docs`), and generates `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`. |
| `scripts/build_and_checksum_release_apks.py` | Compiles release APKs, calculates SHA-256 digests, and generates `SHA256SUMS.txt`. |
| `scripts/publish_play_store_track.py` | Deploys release app bundle (`.aab`) to Play Store internal testing tracks using Fastlane supply. |
| `.github/workflows/pages.yml` | Automatically deploys a single-page HTML landing site (`docs/index.html`) with direct download buttons and scannable QR code on tag release. |
| `.github/workflows/release.yml` / `.github/workflows/deploy.yml` | Both verify pushed `v*` release tags match `versionName` in `app/build.gradle.kts` and `CITATION.cff` before building. |

---

## 2. Code Quality, Security & Architecture Automation Tools

| Script | Description |
| :--- | :--- |
| `scripts/validate_vector_tints.py` | Audits all 24dp Material vector drawables to ensure valid theme attributes (`?attr/...`) and vector XML tags. |
| `scripts/validate_format_specifiers.py` | Audits format specifiers (`%1$s`, `%2$d`) across all 6 translation files (`values`, `values-hi`, `values-mr`, `values-gu`, `values-ta`, `values-bn`) for 100% argument parity. |
| `scripts/verify_room_migration_diff.py` | Compares Room database version in `AppDatabase.java` with exported schema JSON files (`9.json`) to verify schema continuity. |
| `scripts/test_backup_roundtrip.py` | Audits `BackupHelper` ZIP/JSON structure, portable versioning, and Zip-Slip path security validation. |
| `scripts/audit_accessibility_targets.py` | Audits layout XMLs for WCAG 48dp touch targets, TalkBack announcements (`AccessibilityUtils`), and content descriptions. |
| `scripts/audit_apk_size_breakdown.py` | Analyzes release APK sizes and enforces a 40 MB size ceiling for per-ABI split APKs. |
| `scripts/check_livedata_observer_memory.py` | Audits activities for LiveData observer lifecycle binding and BroadcastReceiver unregistration. |
| `scripts/check_intent_action_export.py` | Audits `AndroidManifest.xml` components for explicit `android:exported` flags and intent redirection safety. |
| `scripts/check_unit_test_duration.py` | Audits JVM unit test methods and profiles execution time. |
| `scripts/check_vault_search_index.py` | Verifies SQL LIKE search query indexing on recipe titles, chefs, ingredients, and custom labels. |
| `scripts/check_target_sdk_version.py` | Audits `compileSdk = 37`, `targetSdk = 37`, and `minSdk = 24` configuration. |
| `scripts/check_exoplayer_cleanup.py` | Audits `RecipeMediaController.java` for Jetpack Media3 ExoPlayer lifecycle release cleanup. |
| `scripts/generate_license_attribution.py` | Scans Gradle dependencies and updates `NOTICE` file with third-party license attributions. |
| `scripts/test_import_parsers.py` | Audits `WebRecipeParserUtil` and `LinkParserUtil` across 5 video import platforms and Schema.org JSON-LD parsing. |
| `scripts/check_dependency_updates.py` | Audits `gradle/libs.versions.toml` catalog and Gradle dependency declarations. |
| `scripts/generate_sample_recipe_vault.py` | Generates synthetic test recipe vaults (50+ recipes) for Room DAO performance benchmarking. |
| `scripts/run_fastlane_screengrab.py` | Audits Fastlane Screengrab configuration and screenshot output directories. See the [release screenshot checklist](fastlane-screenshot-checklist.md). |
| `scripts/check_markdown_links.py` | Audits relative Markdown links across all documentation files for broken references. |
| `scripts/verify_dependency_lockfile.py` | Audits Version Catalog toml structure and dependency locking. |
| `scripts/audit_proguard_keep_rules.py` | Audits ProGuard keep rules for Room, Gson, and Media3 ExoPlayer. |
| `scripts/check_app_startup_latency.py` | Audits `AnnapurnaApp.java` and Android 12+ SplashScreen API setup. |
| `scripts/profile_ui_rendering_jank.py` | Audits layout XML view hierarchy depth (max 10 levels). |
| `scripts/check_material3_color_contrast.py` | Audits `values/colors.xml` and `values-night/colors.xml` across all 5 Spice Themes. |
| `scripts/check_media_storage_quota.py` | Audits `LocalMediaStorageHelper.java` and `MediaStorageCleanupUtil.java` for photo/video size bounds & cleanup. |
| `scripts/check_tts_voice_parameters.py` | Audits `TtsLanguageHelper.java` for TTS locale routing across all 6 supported languages. |
| `scripts/check_widget_refresh_cycle.py` | Audits `TodayMealWidgetProvider.java` and `GlanceWidgetHelper.java` for AppWidget update handling. |
| `scripts/check_sqlite_vacuum_fragmentation.py` | Audits `AppDatabase.java` for Room versioning and WAL mode settings. |
| `scripts/check_unsaved_changes_dialogs.py` | Audits `AddRecipeActivity.java` for unsaved changes navigation guards. |
| `scripts/check_deep_link_routes.py` | Audits `AndroidManifest.xml` and `LinkParserUtil.java` for deep link parsing & URL routing safety. |
| `scripts/test_web_importer_user_agent.py` | Audits `AddRecipeImportHelper.java` and `WebRecipeParserUtil.java` for HTTP User-Agent headers & timeout limits. |
| `scripts/check_macro_balance_thresholds.py` | Audits `RecipeDetailHelper.java` and `MacroNutritionalChartHelper.java` for daily macro percentage bounds. |
| `scripts/check_grocery_auto_purge.py` | Audits `GroceryListActivity.java` and `GroceryDao.java` for purchased item clear actions & Undo recovery. |
| `scripts/check_uncaught_exception_handler.py` | Audits `AnnapurnaApp.java` and `BaseActivity.java` for exception handling & crash resilience. |
| `scripts/check_translations.py` | Audits string resource key parity across all 6 supported locales. |
| `scripts/generate_hd_banners.py` | Renders 2x HD showcase banners and spice themes palette graphics. |
| `scripts/generate_download_qr.py` | Generates a high-res scannable QR code PNG for direct release APK download. |

---

## 3. Repository Automations (12)

Status as of 2026-12-31. All of the twelve planned automations have landed on `master`.

| # | Automation | Workflow | What it does | Status |
| :--- | :--- | :--- | :--- | :--- |
| 1 | Path-filtered Android CI | `.github/workflows/android.yml` | Runs Android checks only for relevant paths, with timeouts, APK artifact, and a CI OK aggregator job. | Landed |
| 2 | Nightly instrumented tests | `.github/workflows/instrumented-nightly.yml` | Nightly Room migration emulator tests (API 26/35, database paths). | Landed |
| 3 | Coverage delta comment | `.github/workflows/coverage-delta.yml` | Posts a coverage-delta comment on pull requests. | Landed |
| 4 | Workflow security scan | `.github/workflows/workflow-security.yml` | Scans workflow files for security issues. | Landed |
| 5 | Gradle dependency submission | `.github/workflows/gradle-dependencies.yml` | Submits the Gradle dependency graph and generates verification metadata. | Landed |
| 6 | Release verification / SBOM | `.github/workflows/release-verification.yml` | Verifies release APK/AAB checksums and generates an SBOM. | Landed |
| 7 | WOCS assignment expiry | `.github/workflows/assignment-expiry.yml` | Daily: warns assignees of `wocs` issues after 10 days without assignee activity (assignment, comment, or linked PR), then unassigns only after a further 3-day grace period. A warning always precedes unassignment. Manual runs default to dry-run. | Landed (batch C) |
| 8 | Duplicate PR detection | `.github/workflows/duplicate-detection.yml` | On PR open/reopen/ready: comments (updating its own earlier comment) when another open PR references the same issue or overlaps heavily in files and title. Comment-only: it never closes, labels, or blocks a PR, and checks out no PR code. | Landed (batch C) |
| 9 | Screenshot accessibility regression | `.github/workflows/screenshot-accessibility.yml` + `ScreenshotAccessibilityTest.java` | Robolectric native-graphics renders of the About screen in English, Hindi, RTL (Arabic locale, mirrored layout), and large text; asserts non-blank output and labelled clickable views, and uploads PNGs as a CI artifact for review. No new dependencies; promote a reviewed PNG to a golden image before enabling pixel-diff assertions. | Landed (batch C) |
| 10 | Lint baseline ratchet | `.github/workflows/screenshot-accessibility.yml` + `app/lint-baseline.xml` | Runs `lintDebug` and fails if error/fatal counts exceed the (currently empty) baseline, or if a baselined warning count grows. The baseline must only shrink: fix issues, then regenerate with `./gradlew :app:updateLintBaseline` and review the diff. | Landed (batch C) |
| 11 | Version metadata drift guard | `.github/workflows/pr-quality.yml` + `scripts/check_version_consistency.py` | Verifies versionName/versionCode agree across Gradle, Fastlane metadata and changelogs; also run by `scripts/run_all_audits.py`. Translation (Bengali) format validation and the Fastlane Hindi changelog landed with this batch. | Landed |
| 12 | Room schema guard | `.github/workflows/pr-quality.yml` + `scripts/check_room_schema.py` | Verifies the exported Room schema matches the database version and migration coverage; also run by `scripts/run_all_audits.py`. | Landed |
