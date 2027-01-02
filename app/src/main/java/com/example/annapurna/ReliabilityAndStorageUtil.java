// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.os.StatFs;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Local reliability and comfort helpers: unsaved recipe draft recovery,
 * storage usage breakdown, incoming share text size cap, free disk space
 * checks, backup ZIP dry run validation, and ordered recipe paging navigation.
 */
public final class ReliabilityAndStorageUtil {

    private static final String TAG_STORAGE_CHECK = "StorageCheck";
    private static final String TAG_BACKUP_DRY_RUN = "BackupDryRun";
    private static final String PREFS_DRAFT = "unsaved_recipe_draft";
    private static final String KEY_TITLE = "draft_title";
    private static final String KEY_CHEF = "draft_chef";
    private static final String KEY_INGREDIENTS = "draft_ingredients";
    private static final String KEY_INSTRUCTIONS = "draft_instructions";
    private static final String KEY_NOTES = "draft_notes";

    public static final int MAX_INCOMING_SHARE_CHARS = 16_000;

    public static final class RecipeDraft {
        public final String title;
        public final String chef;
        public final String ingredients;
        public final String instructions;
        public final String notes;

        public RecipeDraft(String title, String chef, String ingredients,
                           String instructions, String notes) {
            this.title = nonNull(title);
            this.chef = nonNull(chef);
            this.ingredients = nonNull(ingredients);
            this.instructions = nonNull(instructions);
            this.notes = nonNull(notes);
        }

        public boolean hasContent() {
            return !title.trim().isEmpty()
                    || !ingredients.trim().isEmpty()
                    || !instructions.trim().isEmpty();
        }
    }

    public static final class StorageBreakdown {
        public final long thumbnailsBytes;
        public final long videosBytes;
        public final long cacheBytes;
        public final long totalBytes;

        public StorageBreakdown(long thumbnailsBytes, long videosBytes, long cacheBytes) {
            this.thumbnailsBytes = Math.max(0L, thumbnailsBytes);
            this.videosBytes = Math.max(0L, videosBytes);
            this.cacheBytes = Math.max(0L, cacheBytes);
            this.totalBytes = this.thumbnailsBytes + this.videosBytes + this.cacheBytes;
        }

        public String summaryText(Context context) {
            return context.getString(R.string.settings_storage_breakdown_message,
                    toMb(thumbnailsBytes), toMb(videosBytes), toMb(cacheBytes), toMb(totalBytes));
        }

        private static double toMb(long bytes) {
            return bytes / (1024.0 * 1024.0);
        }
    }

    public static final class DryRunReport {
        public final boolean valid;
        public final int entryCount;
        public final String message;

        public DryRunReport(boolean valid, int entryCount, String message) {
            this.valid = valid;
            this.entryCount = entryCount;
            this.message = message;
        }
    }

    private ReliabilityAndStorageUtil() {
    }

    public static void saveDraft(Context context, RecipeDraft draft) {
        if (context == null || draft == null || !draft.hasContent()) return;
        context.getSharedPreferences(PREFS_DRAFT, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_TITLE, draft.title)
                .putString(KEY_CHEF, draft.chef)
                .putString(KEY_INGREDIENTS, draft.ingredients)
                .putString(KEY_INSTRUCTIONS, draft.instructions)
                .putString(KEY_NOTES, draft.notes)
                .apply();
    }

    public static RecipeDraft loadDraft(Context context) {
        if (context == null) return null;
        android.content.SharedPreferences prefs =
                context.getSharedPreferences(PREFS_DRAFT, Context.MODE_PRIVATE);
        RecipeDraft draft = new RecipeDraft(
                prefs.getString(KEY_TITLE, ""),
                prefs.getString(KEY_CHEF, ""),
                prefs.getString(KEY_INGREDIENTS, ""),
                prefs.getString(KEY_INSTRUCTIONS, ""),
                prefs.getString(KEY_NOTES, ""));
        return draft.hasContent() ? draft : null;
    }

    public static void clearDraft(Context context) {
        if (context == null) return;
        context.getSharedPreferences(PREFS_DRAFT, Context.MODE_PRIVATE)
                .edit().clear().apply();
    }

    /** Caps excessively large ACTION_SEND text payloads so the UI never freezes. */
    public static String sanitizeIncomingShareText(String raw) {
        if (raw == null) return "";
        if (raw.length() <= MAX_INCOMING_SHARE_CHARS) return raw;
        return raw.substring(0, MAX_INCOMING_SHARE_CHARS);
    }

    /** Checks available storage space before copying large videos or exporting backups. */
    public static boolean hasEnoughFreeSpace(File directory, long requiredBytes) {
        if (directory == null || requiredBytes <= 0) return true;
        try {
            File target = directory.exists() ? directory : directory.getParentFile();
            if (target == null || !target.exists()) return true;
            StatFs stats = new StatFs(target.getAbsolutePath());
            return stats.getAvailableBytes() >= requiredBytes;
        } catch (Exception e) {
            AppLog.warn(TAG_STORAGE_CHECK, "Could not inspect free disk space", e);
            return true;
        }
    }

    public static StorageBreakdown computeStorageBreakdown(Context context) {
        if (context == null) return new StorageBreakdown(0L, 0L, 0L);
        long photos = directorySize(new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS));
        long videos = directorySize(new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_VIDEOS));
        long cache = directorySize(context.getCacheDir());
        return new StorageBreakdown(photos, videos, cache);
    }

    private static long directorySize(File dir) {
        if (dir == null || !dir.exists()) return 0L;
        long total = 0L;
        File[] children = dir.listFiles();
        if (children == null) return 0L;
        for (File child : children) {
            if (child.isFile()) total += child.length();
            else if (child.isDirectory()) total += directorySize(child);
        }
        return total;
    }

    /** Validates ZIP archive readability and Zip Slip path safety without touching Room. */
    public static DryRunReport validateBackupZipDryRun(File zipFile) {
        if (zipFile == null || !zipFile.exists() || !zipFile.isFile()) {
            return new DryRunReport(false, 0, "Backup file not found.");
        }
        int count = 0;
        boolean hasJson = false;
        try (ZipFile zip = new ZipFile(zipFile)) {
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name == null || name.contains("..") || name.startsWith("/") || name.startsWith("\\")) {
                    return new DryRunReport(false, count, "Unsafe entry path detected: " + name);
                }
                if (name.toLowerCase(Locale.ROOT).endsWith(".json")) {
                    hasJson = true;
                }
                count++;
            }
            if (count == 0 || !hasJson) {
                return new DryRunReport(false, count, "Archive does not contain a backup JSON manifest.");
            }
            return new DryRunReport(true, count, "Backup archive passed dry run check.");
        } catch (Exception e) {
            AppLog.warn(TAG_BACKUP_DRY_RUN, "Backup ZIP dry run validation failed", e);
            return new DryRunReport(false, count, "Corrupted or unreadable ZIP archive.");
        }
    }

    /** Returns the previous or next recipe ID from an ordered list, or -1 at boundaries. */
    public static int adjacentRecipeId(List<Integer> orderedIds, int currentId, int delta) {
        if (orderedIds == null || orderedIds.isEmpty()) return -1;
        int idx = orderedIds.indexOf(currentId);
        if (idx < 0) return -1;
        int nextIdx = idx + delta;
        if (nextIdx < 0 || nextIdx >= orderedIds.size()) return -1;
        return orderedIds.get(nextIdx);
    }

    private static String nonNull(String s) { return s == null ? "" : s; }
}
