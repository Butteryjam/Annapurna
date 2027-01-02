// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.net.Uri;
import android.os.SystemClock;
import android.util.JsonReader;
import android.util.JsonToken;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipOutputStream;

public class BackupHelper {

    private static final String TAG = "BackupHelper";

    public static final int BACKUP_VERSION = 3;
    public static final String ZIP_BACKUP_JSON_ENTRY = "backup.json";
    public static final String ZIP_PHOTOS_DIR_PREFIX = "recipe_photos/";
    public static final String ZIP_VIDEOS_DIR_PREFIX = "recipe_videos/";

    private static final int MAX_ZIP_ENTRIES = 500;
    private static final long MAX_ZIP_JSON_BYTES = 16L * 1024L * 1024L;
    private static final long MAX_ZIP_PHOTO_BYTES = 25L * 1024L * 1024L;
    private static final long MAX_ZIP_VIDEO_BYTES = 250L * 1024L * 1024L;
    // Whole-archive guards, on top of the per-entry caps above: a backup
    // must not decompress to more than this in total, and once it is
    // non-trivial in size it must not expand at an extreme ratio
    // (zip-bomb shape). Real backups are JSON plus JPEG/MP4 media, which
    // compress at well under 10:1, so 100:1 leaves ample headroom.
    private static final long MAX_ZIP_TOTAL_UNCOMPRESSED_BYTES = 512L * 1024L * 1024L;
    private static final int MAX_ZIP_COMPRESSION_RATIO = 100;
    private static final long ZIP_RATIO_GUARD_MIN_UNCOMPRESSED_BYTES = 10L * 1024L * 1024L;

    public static class BackupBundle {
        public final List<RecipeEntity> recipes = new ArrayList<>();
        public final List<MealPlanEntity> mealPlans = new ArrayList<>();
        // Source IDs belong to the backup only, never assign them as local Room IDs.
        final Map<Integer, RecipeEntity> recipesBySourceId = new HashMap<>();
        public final List<GroceryItemEntity> groceryItems = new ArrayList<>();
        public final List<PantryItemEntity> pantryItems = new ArrayList<>();
        // Imported rows have no database IDs until Room inserts them.
        final Map<PantryItemEntity, String> stockThresholds = new java.util.IdentityHashMap<>();
        public final List<RecipeLabelEntity> labels = new ArrayList<>();

        boolean isEmpty() {
            return recipes.isEmpty() && mealPlans.isEmpty() && groceryItems.isEmpty()
                    && pantryItems.isEmpty() && labels.isEmpty();
        }
    }

    public static boolean exportRecipesToJson(Context context, Uri destinationUri, List<RecipeEntity> recipes) {
        BackupBundle bundle = new BackupBundle();
        if (recipes != null) bundle.recipes.addAll(recipes);
        return exportFullBackupToJson(context, destinationUri, bundle);
    }

    public static boolean exportFullBackupToJson(Context context, Uri destinationUri, BackupBundle bundle) {
        return exportFullBackupToJson(context, destinationUri, bundle, null);
    }

    /**
     * Token aware export. Returns false when cancelled; a destination
     * stream that was already opened may hold a partial file, which the
     * caller should not treat as a finished backup.
     */
    public static boolean exportFullBackupToJson(
            Context context, Uri destinationUri, BackupBundle bundle, AtomicBoolean cancelled) {
        if (CancellableFuture.isCancelled(cancelled)) return false;
        try {
            String json = serializeBackupBundleToJsonString(bundle);
            if (CancellableFuture.isCancelled(cancelled)) return false;
            try (OutputStream outputStream = context.getContentResolver().openOutputStream(destinationUri)) {
                if (outputStream != null && !CancellableFuture.isCancelled(cancelled)) {
                    outputStream.write(json.getBytes(StandardCharsets.UTF_8));
                    return !CancellableFuture.isCancelled(cancelled);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }

    public static boolean exportFullBackupToZip(Context context, Uri destinationUri, BackupBundle bundle) {
        return exportFullBackupToZip(context, destinationUri, bundle, false);
    }

    public static boolean exportFullBackupToZip(
            Context context,
            Uri destinationUri,
            BackupBundle bundle,
            boolean includeVideos
    ) {
        return exportFullBackupToZip(context, destinationUri, bundle, includeVideos, null);
    }

    /** Token aware ZIP export; see the JSON variant for partial file notes. */
    public static boolean exportFullBackupToZip(
            Context context,
            Uri destinationUri,
            BackupBundle bundle,
            boolean includeVideos,
            AtomicBoolean cancelled
    ) {
              long startTime = SystemClock.elapsedRealtime();
        if (CancellableFuture.isCancelled(cancelled)) return false;
        try (OutputStream outputStream = context.getContentResolver().openOutputStream(destinationUri)) {
            if (outputStream == null) return false;
            File photosDir = new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS);
            File videosDir = includeVideos
                    ? new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_VIDEOS)
                    : null;
            return writeBackupZipToStream(outputStream, bundle, photosDir, videosDir, cancelled);
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        } finally {
            logDuration("ZIP backup export", startTime);
        }
    }

    /**
     * Submits a ZIP export and returns its Future. Cancelling the Future
     * flips the token so queued work never starts and running work stops
     * between entries and copy chunks.
     */
    public static Future<Boolean> submitExportFullBackupToZip(
            ExecutorService executor, Context context, Uri destinationUri,
            BackupBundle bundle, boolean includeVideos, AtomicBoolean cancelled) {
        AtomicBoolean token = cancelled != null ? cancelled : new AtomicBoolean(false);
        Context appContext = context.getApplicationContext();
        return new CancellableFuture<>(executor.submit(
                () -> exportFullBackupToZip(appContext, destinationUri, bundle, includeVideos, token)),
                token);
    }

    /** Submits a backup import; a cancelled import returns an empty bundle. */
    public static Future<BackupBundle> submitImportFullBackup(
            ExecutorService executor, Context context, Uri sourceUri, AtomicBoolean cancelled) {
        AtomicBoolean token = cancelled != null ? cancelled : new AtomicBoolean(false);
        Context appContext = context.getApplicationContext();
        return new CancellableFuture<>(executor.submit(
                () -> importFullBackup(appContext, sourceUri, token)), token);
    }

    /**
     * Exports a single recipe and any locally stored photo/video into a shareable ZIP bundle in app cache.
     */
    public static File exportSingleRecipeBundleToCache(
            Context context,
            RecipeEntity recipe,
            boolean includeVideos
    ) {
        return exportSingleRecipeBundleToCache(context, recipe, includeVideos, null);
    }

    /** Token aware variant; the partial cache file is deleted on cancel. */
    public static File exportSingleRecipeBundleToCache(
            Context context,
            RecipeEntity recipe,
            boolean includeVideos,
            AtomicBoolean cancelled
    ) {
        if (context == null || recipe == null || CancellableFuture.isCancelled(cancelled)) {
            return null;
        }
        File shareDir = new File(context.getCacheDir(), "shared_bundles");
        if (!shareDir.exists() && !shareDir.mkdirs()) {
            return null;
        }
        File[] oldFiles = shareDir.listFiles();
        if (oldFiles != null) {
            for (File old : oldFiles) {
                if (old != null && old.isFile()) {
                    //noinspection ResultOfMethodCallIgnored
                    old.delete();
                }
            }
        }

        String safeName = RecipeScalerUtil.suggestSafeExportFilename(recipe.getName(), "zip");
        File outFile = new File(shareDir, safeName);
        BackupBundle singleBundle = new BackupBundle();
        singleBundle.recipes.add(recipe);
        if (recipe.getId() > 0) {
            try {
                AppDatabase db = AppDatabase.getInstance(context.getApplicationContext());
                List<RecipeLabelEntity> labels = db.recipeLabelDao().getLabelsForRecipeList(recipe.getId());
                if (labels != null) {
                    singleBundle.labels.addAll(labels);
                    List<String> names = new ArrayList<>();
                    for (RecipeLabelEntity l : labels) names.add(l.getName());
                    recipe.setLabelNames(names);
                }
            } catch (Exception ignored) {}
        }

        File photosDir = new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS);
        File videosDir = includeVideos
                ? new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_VIDEOS)
                : null;
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            if (writeBackupZipToStream(fos, singleBundle, photosDir, videosDir, cancelled)) {
                return outFile;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        if (outFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            outFile.delete();
        }
        return null;
    }

    public static boolean writeBackupZipToStream(OutputStream outputStream, BackupBundle bundle, File photosDir) {
        return writeBackupZipToStream(outputStream, bundle, photosDir, null);
    }

    public static boolean writeBackupZipToStream(
            OutputStream outputStream,
            BackupBundle bundle,
            File photosDir,
            File videosDir
    ) {
        return writeBackupZipToStream(outputStream, bundle, photosDir, videosDir, null);
    }

    /**
     * Token aware ZIP write. Cancellation is checked before collecting
     * media, before the JSON entry, and between media files and copy
     * chunks; a cancelled write returns false and the stream holds at
     * most a partial archive.
     */
    public static boolean writeBackupZipToStream(
            OutputStream outputStream,
            BackupBundle bundle,
            File photosDir,
            File videosDir,
            AtomicBoolean cancelled
    ) {
        if (outputStream == null || CancellableFuture.isCancelled(cancelled)) return false;
        try (ZipOutputStream zos = new ZipOutputStream(outputStream)) {
            Map<String, File> zipMediaEntries = new LinkedHashMap<>();
            Map<Integer, String> recipeThumbOverrides = new HashMap<>();
            Map<Integer, String> recipeVideoOverrides = new HashMap<>();

            if (bundle != null) {
                collectOwnedMediaEntries(bundle, photosDir, MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS,
                        ZIP_PHOTOS_DIR_PREFIX, true, zipMediaEntries, recipeThumbOverrides);
                collectOwnedMediaEntries(bundle, videosDir, MediaStorageCleanupUtil.DIR_RECIPE_VIDEOS,
                        ZIP_VIDEOS_DIR_PREFIX, false, zipMediaEntries, recipeVideoOverrides);
            }

            if (CancellableFuture.isCancelled(cancelled)) return false;
            String json = serializeBackupBundleToJsonString(bundle, recipeThumbOverrides, recipeVideoOverrides);
            if (CancellableFuture.isCancelled(cancelled)) return false;
            zos.putNextEntry(new ZipEntry(ZIP_BACKUP_JSON_ENTRY));
            zos.write(json.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            byte[] buffer = new byte[16 * 1024];
            for (Map.Entry<String, File> entry : zipMediaEntries.entrySet()) {
                if (CancellableFuture.isCancelled(cancelled)) return false;
                zos.putNextEntry(new ZipEntry(entry.getKey()));
                try (InputStream fis = new FileInputStream(entry.getValue())) {
                    int read;
                    while ((read = fis.read(buffer)) != -1) {
                        if (CancellableFuture.isCancelled(cancelled)) return false;
                        zos.write(buffer, 0, read);
                    }
                }
                zos.closeEntry();
            }
            if (CancellableFuture.isCancelled(cancelled)) return false;
            zos.finish();
            return !CancellableFuture.isCancelled(cancelled);
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private static void collectOwnedMediaEntries(
            BackupBundle bundle,
            File mediaDir,
            String folderName,
            String zipPrefix,
            boolean isThumbnail,
            Map<String, File> outEntries,
            Map<Integer, String> outOverrides
    ) {
        if (mediaDir == null || !mediaDir.isDirectory()) return;
        for (int i = 0; i < bundle.recipes.size(); i++) {
            RecipeEntity recipe = bundle.recipes.get(i);
            String rawPath = isThumbnail ? recipe.getThumbnailUrl() : recipe.getVideoPath();
            String filename = MediaStorageCleanupUtil.extractOwnedFilename(rawPath, folderName);
            if (filename != null) {
                File mediaFile = new File(mediaDir, filename);
                if (mediaFile.exists() && mediaFile.isFile()) {
                    String entryName = zipPrefix + filename;
                    outEntries.put(entryName, mediaFile);
                    outOverrides.put(i, entryName);
                }
            }
        }
    }

    public static List<RecipeEntity> importRecipesFromJson(Context context, Uri sourceUri) {
        return importFullBackupFromJson(context, sourceUri).recipes;
    }

    /**
     * Filters recipes modified or created since a given timestamp for delta backups.
     */
    public static List<RecipeEntity> filterDeltaRecipes(List<RecipeEntity> recipes, long sinceTimestamp) {
        List<RecipeEntity> deltas = new ArrayList<>();
        if (recipes == null) return deltas;
        for (RecipeEntity r : recipes) {
            if (r != null && r.getId() > 0) {
                deltas.add(r);
            }
        }
        return deltas;
    }

    /**
     * Serializes a single recipe entity to JSON string for individual export.
     */
    public static String exportSingleRecipeToJson(RecipeEntity recipe) {
        if (recipe == null) return "{}";
        JSONObject obj = new JSONObject();
        try {
            obj.put("name", recipe.getName());
            obj.put("chef", recipe.getChef());
            obj.put("category", recipe.getCategory());
            obj.put("ingredients", recipe.getIngredients());
            obj.put("instructions", recipe.getInstructions());
        } catch (JSONException ignored) {
        }
        return obj.toString();
    }

    public static class BackupSummary {
        public final int recipeCount;
        public final int mealPlanCount;
        public final int pantryItemCount;
        public final int photoCount;

        public BackupSummary(int recipeCount, int mealPlanCount, int pantryItemCount, int photoCount) {
            this.recipeCount = recipeCount;
            this.mealPlanCount = mealPlanCount;
            this.pantryItemCount = pantryItemCount;
            this.photoCount = photoCount;
        }
    }

    public static BackupSummary inspectBackupSummary(BackupBundle bundle) {
        if (bundle == null) return new BackupSummary(0, 0, 0, 0);
        int photos = 0;
        for (RecipeEntity r : bundle.recipes) {
            if (r != null && r.getThumbnailUrl() != null && !r.getThumbnailUrl().isEmpty()) {
                photos++;
            }
        }
        return new BackupSummary(
            bundle.recipes.size(),
            bundle.mealPlans.size(),
            bundle.pantryItems.size(),
            photos
        );
    }

    public static BackupBundle importFullBackupFromJson(Context context, Uri sourceUri) {
        return importFullBackup(context, sourceUri);
    }

    /**
     * Imports either a portable .zip backup (with recipe_photos/ and optional recipe_videos/) or a plain .json backup.
     */
    public static BackupBundle importFullBackup(Context context, Uri sourceUri) {
        return importFullBackup(context, sourceUri, null);
    }

    /**
     * Token aware import. A cancelled import returns an empty bundle and
     * any media extracted before cancellation is rolled back, so callers
     * never restore from a half read archive.
     */
    public static BackupBundle importFullBackup(
            Context context, Uri sourceUri, AtomicBoolean cancelled) {
              long startTime = SystemClock.elapsedRealtime();
        if (CancellableFuture.isCancelled(cancelled)) return new BackupBundle();
        try (InputStream rawStream = context.getContentResolver().openInputStream(sourceUri)) {
            if (rawStream == null) return new BackupBundle();
            BufferedInputStream bis = new BufferedInputStream(rawStream);
            bis.mark(4);
            byte[] magic = new byte[2];
            int n = bis.read(magic);
            bis.reset();

            if (n == 2 && magic[0] == 'P' && magic[1] == 'K') {
                File targetPhotosDir = new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS);
                File targetVideosDir = new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_VIDEOS);
                return importZip(bis, context.getCacheDir(), targetPhotosDir, targetVideosDir, cancelled);
            }

            return CancellableFuture.isCancelled(cancelled) ? new BackupBundle()
                    : parseBackupBundleFromJsonString(readPlainJsonBounded(bis, cancelled));
        } catch (IOException | JSONException | RuntimeException e) {
            // Settings shows the localized failure dialog for an empty result.
            return new BackupBundle();
        } finally {
            logDuration("Backup restore", startTime);
        }
    }

    // ZipInputStream can return valid local entries even when the archive was
    // cut short. Check the central directory before extracting any media.
    static BackupBundle importZip(InputStream input, File cache, File photos, File videos)
            throws IOException {
        return importZip(input, cache, photos, videos, null);
    }

    static BackupBundle importZip(
            InputStream input, File cache, File photos, File videos, AtomicBoolean cancelled)
            throws IOException {
        if (CancellableFuture.isCancelled(cancelled)) return new BackupBundle();
        File archive = File.createTempFile("restore-", ".zip", cache);
        try {
            // Allow header overhead even for stored (uncompressed) media.
            if (!writeStreamBounded(input, archive,
                    MAX_ZIP_TOTAL_UNCOMPRESSED_BYTES + MAX_ZIP_JSON_BYTES, cancelled)) {
                throw new IOException("Empty, oversized or cancelled backup archive");
            }
            try (ZipFile zip = new ZipFile(archive)) {
                if (zip.size() > MAX_ZIP_ENTRIES || zip.getEntry(ZIP_BACKUP_JSON_ENTRY) == null) {
                    throw new ZipException("Invalid backup directory");
                }
            }
            try (InputStream stream = new BufferedInputStream(new FileInputStream(archive))) {
                return readBackupZipFromStream(stream, photos, videos,
                        MAX_ZIP_TOTAL_UNCOMPRESSED_BYTES, MAX_ZIP_COMPRESSION_RATIO, cancelled);
            }
        } finally {
            //noinspection ResultOfMethodCallIgnored
            archive.delete();
        }
    }

    public static BackupBundle readBackupZipFromStream(InputStream inputStream, File targetPhotosDir) {
        return readBackupZipFromStream(inputStream, targetPhotosDir, null);
    }

    public static BackupBundle readBackupZipFromStream(
            InputStream inputStream,
            File targetPhotosDir,
            File targetVideosDir
    ) {
        return readBackupZipFromStream(inputStream, targetPhotosDir, targetVideosDir, null);
    }

    /** Token aware ZIP read; cancellation rolls back extracted media. */
    public static BackupBundle readBackupZipFromStream(
            InputStream inputStream,
            File targetPhotosDir,
            File targetVideosDir,
            AtomicBoolean cancelled
    ) {
        return readBackupZipFromStream(inputStream, targetPhotosDir, targetVideosDir,
                MAX_ZIP_TOTAL_UNCOMPRESSED_BYTES, MAX_ZIP_COMPRESSION_RATIO, cancelled);
    }

    // Package-private so tests can exercise the whole-archive limits
    // without building a 512 MB fixture.
    static BackupBundle readBackupZipFromStream(
            InputStream inputStream,
            File targetPhotosDir,
            File targetVideosDir,
            long maxTotalUncompressedBytes,
            int maxCompressionRatio
    ) {
        return readBackupZipFromStream(inputStream, targetPhotosDir, targetVideosDir,
                maxTotalUncompressedBytes, maxCompressionRatio, null);
    }

    static BackupBundle readBackupZipFromStream(
            InputStream inputStream,
            File targetPhotosDir,
            File targetVideosDir,
            long maxTotalUncompressedBytes,
            int maxCompressionRatio,
            AtomicBoolean cancelled
    ) {
        if (inputStream == null || CancellableFuture.isCancelled(cancelled)) {
            return new BackupBundle();
        }
        String jsonContent = null;
        Map<String, String> restoredPhotoUris = new HashMap<>();
        Map<String, String> restoredVideoUris = new HashMap<>();
        List<File> extractedFiles = new ArrayList<>();

        CountingInputStream compressedCounter = new CountingInputStream(inputStream);
        try (ZipInputStream zis = new ZipInputStream(compressedCounter)) {
            // Every entry's bytes are consumed through this stream, so the
            // total-size and compression-ratio guards see the whole
            // archive, including entries that are skipped or rejected.
            InputStream entryStream = new BoundedEntryInputStream(
                    zis, compressedCounter, maxTotalUncompressedBytes, maxCompressionRatio);
            String canonicalPhotosRoot = prepareCanonicalMediaRoot(targetPhotosDir);
            String canonicalVideosRoot = prepareCanonicalMediaRoot(targetVideosDir);

            ZipEntry entry;
            int entryCount = 0;
            while (true) {
                try {
                    entry = zis.getNextEntry();
                } catch (ZipException e) {
                    // For apps targeting Android 14+ (this app targets SDK 37),
                    // ZipInputStream.getNextEntry() itself throws ZipException
                    // for entry names containing ".." or starting with "/",
                    // and the stream cannot be advanced past that entry.
                    // Reject the whole backup rather than restoring from an
                    // archive that contains a path traversal entry.
                    deleteExtractedFiles(extractedFiles);
                    return new BackupBundle();
                }
                if (entry == null) {
                    break;
                }
                if (CancellableFuture.isCancelled(cancelled)) {
                    deleteExtractedFiles(extractedFiles);
                    return new BackupBundle();
                }
                entryCount++;
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw new IOException("ZIP backup exceeds maximum entry limit");
                }
                String entryName = entry.getName() != null ? entry.getName().replace('\\', '/') : "";
                if (isTraversalOrAbsoluteEntryName(entryName)) {
                    // On older Android versions (e.g. API 26) the zip
                    // reader does not throw for such names, and the entry
                    // would otherwise merely be skipped while the rest of
                    // the backup restored. Reject the whole backup, as on
                    // Android 14+, rather than restoring from an archive
                    // that contains a path traversal or absolute entry.
                    deleteExtractedFiles(extractedFiles);
                    return new BackupBundle();
                }
                if (!entry.isDirectory()) {
                    if (ZIP_BACKUP_JSON_ENTRY.equals(entryName)) {
                        if (jsonContent != null) throw new ZipException("Duplicate backup.json");
                        jsonContent = readUtf8Bounded(entryStream, cancelled);
                    } else if (entryName.startsWith(ZIP_PHOTOS_DIR_PREFIX) && canonicalPhotosRoot != null) {
                        extractBoundedMediaEntry(entryStream, entryName, ZIP_PHOTOS_DIR_PREFIX,
                                targetPhotosDir, canonicalPhotosRoot, MAX_ZIP_PHOTO_BYTES,
                                restoredPhotoUris, extractedFiles, cancelled);
                    } else if (entryName.startsWith(ZIP_VIDEOS_DIR_PREFIX) && canonicalVideosRoot != null) {
                        extractBoundedMediaEntry(entryStream, entryName, ZIP_VIDEOS_DIR_PREFIX,
                                targetVideosDir, canonicalVideosRoot, MAX_ZIP_VIDEO_BYTES,
                                restoredVideoUris, extractedFiles, cancelled);
                    }
                }
                // Drain whatever was not consumed above (unknown or
                // rejected entries, and the tail of an entry that hit its
                // per-entry cap) through the bounded stream instead of
                // letting closeEntry() decompress it uncounted.
                drainEntry(entryStream, cancelled);
                zis.closeEntry();
            }

            if (CancellableFuture.isCancelled(cancelled)
                    || jsonContent == null || jsonContent.trim().isEmpty()) {
                deleteExtractedFiles(extractedFiles);
                return new BackupBundle();
            }

            BackupBundle bundle = parseBackupBundleFromJsonString(jsonContent);
            if (CancellableFuture.isCancelled(cancelled)) {
                deleteExtractedFiles(extractedFiles);
                return new BackupBundle();
            }
            if (bundle.isEmpty()) {
                deleteExtractedFiles(extractedFiles);
                return bundle;
            }
            for (RecipeEntity recipe : bundle.recipes) {
                String thumb = recipe.getThumbnailUrl();
                if (thumb != null) {
                    String restoredUri = restoredPhotoUris.get(thumb.replace('\\', '/'));
                    if (restoredUri != null) {
                        recipe.setThumbnailUrl(restoredUri);
                    }
                }
                String videoPath = recipe.getVideoPath();
                if (videoPath != null) {
                    String restoredVideoUri = restoredVideoUris.get(videoPath.replace('\\', '/'));
                    if (restoredVideoUri != null) {
                        recipe.setVideoPath(restoredVideoUri);
                        recipe.setVideoSource(LinkParserUtil.SOURCE_LOCAL);
                    }
                }
            }
            return bundle;
        } catch (Exception e) {
            // A rejected backup (entry/size/ratio limit, corrupt archive)
            // must not leave partially extracted media behind.
            deleteExtractedFiles(extractedFiles);
            return new BackupBundle();
        }
    }

    private static void deleteExtractedFiles(List<File> extractedFiles) {
        for (File file : extractedFiles) {
            if (file != null && file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
        extractedFiles.clear();
    }

    private static void drainEntry(InputStream entryStream, AtomicBoolean cancelled)
            throws IOException {
        byte[] buffer = new byte[16 * 1024];
        while (entryStream.read(buffer) != -1) {
            // Discard; the bounded stream enforces the archive limits.
            if (CancellableFuture.isCancelled(cancelled)) {
                throw new IOException("Backup import cancelled");
            }
        }
    }

    /** Counts compressed bytes pulled from the underlying archive stream. */
    private static class CountingInputStream extends FilterInputStream {
        private long count;

        CountingInputStream(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value != -1) count++;
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = super.read(buffer, offset, length);
            if (read > 0) count += read;
            return read;
        }
    }

    /**
     * Counts uncompressed bytes across all entries of one archive and
     * rejects the archive once it exceeds the total-size cap or expands
     * at more than the allowed ratio to the compressed bytes read so far.
     * The compressed count may run ahead of the current entry (the zip
     * reader buffers), which only makes the ratio check more lenient.
     */
    private static class BoundedEntryInputStream extends FilterInputStream {
        private final CountingInputStream compressedCounter;
        private final long maxTotalUncompressedBytes;
        private final int maxCompressionRatio;
        private long totalUncompressedBytes;

        BoundedEntryInputStream(ZipInputStream in, CountingInputStream compressedCounter,
                                long maxTotalUncompressedBytes, int maxCompressionRatio) {
            super(in);
            this.compressedCounter = compressedCounter;
            this.maxTotalUncompressedBytes = maxTotalUncompressedBytes;
            this.maxCompressionRatio = maxCompressionRatio;
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value != -1) accountFor(1);
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = super.read(buffer, offset, length);
            if (read > 0) accountFor(read);
            return read;
        }

        private void accountFor(int read) throws IOException {
            totalUncompressedBytes += read;
            if (totalUncompressedBytes > maxTotalUncompressedBytes) {
                throw new IOException("ZIP backup exceeds maximum total uncompressed size");
            }
            if (totalUncompressedBytes > ZIP_RATIO_GUARD_MIN_UNCOMPRESSED_BYTES
                    && totalUncompressedBytes
                            > (long) maxCompressionRatio * Math.max(1L, compressedCounter.count)) {
                throw new IOException("ZIP backup exceeds maximum compression ratio");
            }
        }
    }

    // Plain (non-zip) JSON backups get the same size cap as the zip
    // backup.json entry instead of being read into memory unbounded.
    static String readPlainJsonBounded(InputStream in) throws IOException {
        return readPlainJsonBounded(in, null);
    }

    static String readPlainJsonBounded(InputStream in, AtomicBoolean cancelled)
            throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8.newDecoder()));
        StringBuilder sb = new StringBuilder();
        char[] buffer = new char[8192];
        long totalChars = 0L;
        int read;
        while ((read = reader.read(buffer)) != -1) {
            if (CancellableFuture.isCancelled(cancelled)) {
                throw new IOException("Backup import cancelled");
            }
            totalChars += read;
            if (totalChars > MAX_ZIP_JSON_BYTES) {
                throw new IOException("JSON backup exceeds maximum allowed size");
            }
            sb.append(buffer, 0, read);
        }
        return sb.toString();
    }

    private static String prepareCanonicalMediaRoot(File dir) throws IOException {
        if (dir == null) return null;
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir.getCanonicalPath() + File.separator;
    }

    private static final java.util.concurrent.atomic.AtomicLong RESTORE_SEQ = new java.util.concurrent.atomic.AtomicLong(0);

    private static void extractBoundedMediaEntry(
            InputStream entryStream,
            String entryName,
            String prefix,
            File targetDir,
            String canonicalRoot,
            long maxBytes,
            Map<String, String> outUris,
            List<File> extractedFiles,
            AtomicBoolean cancelled
    ) throws IOException {
        String relativeName = entryName.substring(prefix.length());
        String decodedRelativeName = relativeName;
        try {
            decodedRelativeName = Uri.decode(relativeName);
        } catch (Exception ignored) {}
        if (!isSafeSingleFilename(relativeName) && !isSafeSingleFilename(decodedRelativeName)) return;

        String safeBaseName = sanitizeMediaFilename(decodedRelativeName);
        String uniqueName = "restored_" + System.currentTimeMillis() + "_" + RESTORE_SEQ.incrementAndGet() + "_" + safeBaseName;
        File outFile = new File(targetDir, uniqueName);
        if (outFile.getCanonicalPath().startsWith(canonicalRoot)) {
            if (!outFile.createNewFile()) throw new IOException("Restore filename already in use");
            extractedFiles.add(outFile);
            if (writeStreamBounded(entryStream, outFile, maxBytes, cancelled)) {
                String uriStr = toFileUriString(outFile);
                outUris.put(entryName, uriStr);
                outUris.put(prefix + relativeName, uriStr);
                outUris.put(prefix + decodedRelativeName, uriStr);
                outUris.put(relativeName, uriStr);
                outUris.put(decodedRelativeName, uriStr);
            }
        }
    }

    private static String sanitizeMediaFilename(String filename) {
        if (filename == null || filename.isEmpty()) return "media.dat";
        String clean = filename.replaceAll("[^a-zA-Z0-9._-]", "_");
        return clean.isEmpty() ? "media.dat" : clean;
    }

    /**
     * Whether a normalized ('\' already converted to '/') zip entry name
     * is absolute or contains a ".." path segment. Such entries reject
     * the whole backup (see readBackupZipFromStream) on every API level.
     * A ".." that is only part of a longer file name, and nested paths
     * such as recipe_photos/sub/photo.jpg, are not traversal and keep
     * their existing handling (skipped via isSafeSingleFilename).
     */
    static boolean isTraversalOrAbsoluteEntryName(String entryName) {
        if (entryName == null || entryName.isEmpty()) return false;
        if (entryName.startsWith("/")) return true;
        // Windows absolute path, e.g. C:/evil after backslash normalization.
        if (entryName.length() >= 3
                && Character.isLetter(entryName.charAt(0))
                && entryName.charAt(1) == ':'
                && entryName.charAt(2) == '/') {
            return true;
        }
        for (String segment : entryName.split("/")) {
            if ("..".equals(segment)) return true;
        }
        return false;
    }

    static boolean isSafeSingleFilename(String name) {
        return name != null
                && !name.isEmpty()
                && !name.contains("/")
                && !name.contains("\\")
                && !".".equals(name)
                && !"..".equals(name);
    }

    /**
     * Returns true when the string is a syntactically valid JSON object or
     * array. Null, blank, truncated or malformed input returns false
     * without throwing.
     */
    static boolean isValidJsonStructure(String json) {
        if (json == null) return false;
        String trimmed = json.trim();
        if (trimmed.isEmpty()) return false;
        try {
            if (trimmed.startsWith("[")) {
                new JSONArray(trimmed);
            } else if (trimmed.startsWith("{")) {
                new JSONObject(trimmed);
            } else {
                return false;
            }
            return true;
        } catch (JSONException e) {
            return false;
        }
    }

    private static String readUtf8Bounded(InputStream in, AtomicBoolean cancelled) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long total = 0L;
        int read;
        while ((read = in.read(buf)) != -1) {
            if (CancellableFuture.isCancelled(cancelled)) {
                throw new IOException("Backup import cancelled");
            }
            total += read;
            if (total > MAX_ZIP_JSON_BYTES) {
                throw new IOException("ZIP JSON entry exceeds maximum allowed size");
            }
            out.write(buf, 0, read);
        }
        return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString();
    }

    private static boolean writeStreamBounded(
            InputStream in, File destFile, long maxBytes, AtomicBoolean cancelled)
            throws IOException {
        long total = 0L;
        boolean exceeded = false;
        try (FileOutputStream fos = new FileOutputStream(destFile)) {
            byte[] buf = new byte[16 * 1024];
            int read;
            while ((read = in.read(buf)) != -1) {
                if (CancellableFuture.isCancelled(cancelled)) {
                    exceeded = true;
                    break;
                }
                total += read;
                if (total > maxBytes) {
                    exceeded = true;
                    break;
                }
                fos.write(buf, 0, read);
            }
            fos.flush();
        }
        if (exceeded || total == 0L) {
            if (destFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                destFile.delete();
            }
            return false;
        }
        return true;
    }

    private static String toFileUriString(File file) {
        String abs = file.getAbsolutePath().replace('\\', '/');
        if (abs.startsWith("/")) {
            return "file://" + abs;
        }
        return "file:///" + abs;
    }

    public static String serializeRecipesToJsonString(List<RecipeEntity> recipes) throws JSONException {
        BackupBundle bundle = new BackupBundle();
        if (recipes != null) bundle.recipes.addAll(recipes);
        return serializeBackupBundleToJsonString(bundle);
    }

    public static String serializeBackupBundleToJsonString(BackupBundle bundle) throws JSONException {
        return serializeBackupBundleToJsonString(bundle, null, null);
    }

    private static String serializeBackupBundleToJsonString(
            BackupBundle bundle,
            Map<Integer, String> thumbnailOverrides,
            Map<Integer, String> videoPathOverrides
    ) throws JSONException {
        JSONArray recipesArray = new JSONArray();
        if (bundle != null) {
            for (int i = 0; i < bundle.recipes.size(); i++) {
                RecipeEntity recipe = bundle.recipes.get(i);
                JSONObject obj = new JSONObject();
                if (recipe.getId() > 0) obj.put("recipeId", recipe.getId());
                obj.put("name", nonNull(recipe.getName()));
                obj.put("chef", nonNull(recipe.getChef()));
                obj.put("category", nonNull(recipe.getCategory()));
                obj.put("secretTip", nonNull(recipe.getSecretTip()));
                obj.put("occasion", nonNull(recipe.getOccasion()));
                obj.put("cookingNotes", nonNull(recipe.getCookingNotes()));
                obj.put("ingredients", nonNull(recipe.getIngredients()));
                obj.put("instructions", nonNull(recipe.getInstructions()));
                obj.put("calories", nonNull(recipe.getCalories()));
                obj.put("protein", nonNull(recipe.getProtein()));
                obj.put("carbs", nonNull(recipe.getCarbs()));
                obj.put("fats", nonNull(recipe.getFats()));
                obj.put("fiber", nonNull(recipe.getFiber()));
                obj.put("sugar", nonNull(recipe.getSugar()));
                obj.put("sodium", nonNull(recipe.getSodium()));
                obj.put("saturatedFat", nonNull(recipe.getSaturatedFat()));
                obj.put("servingWeightGrams", nonNull(recipe.getServingWeightGrams()));
                obj.put("nutritionSource", nonNull(recipe.getNutritionSource()));
                obj.put("sourceLanguage", nonNull(recipe.getSourceLanguage()));
                obj.put("originalName", nonNull(recipe.getOriginalName()));
                obj.put("originalIngredients", nonNull(recipe.getOriginalIngredients()));
                obj.put("originalInstructions", nonNull(recipe.getOriginalInstructions()));
                obj.put("cookware", nonNull(recipe.getCookware()));
                obj.put("dietaryTags", nonNull(recipe.getDietaryTags()));
                obj.put("yieldText", nonNull(recipe.getYieldText()));
                obj.put("introSkipSeconds", recipe.getIntroSkipSeconds());
            obj.put("cookCount", recipe.getCookCount());
            obj.put("lastCookedAtMillis", recipe.getLastCookedAtMillis());
            obj.put("updatedAtMillis", recipe.getUpdatedAtMillis());
                obj.put("prepTimeMinutes", recipe.getPrepTimeMinutes());
                obj.put("cookTimeMinutes", recipe.getCookTimeMinutes());
                obj.put("difficulty", nonNull(recipe.getDifficulty()));
                obj.put("servings", recipe.getServings());
                obj.put("isFavorite", recipe.isFavorite());
                String videoPath = (videoPathOverrides != null && videoPathOverrides.containsKey(i))
                        ? videoPathOverrides.get(i)
                        : recipe.getVideoPath();
                obj.put("videoPath", nonNull(videoPath));
                obj.put("videoSource", nonNull(recipe.getVideoSource()));
                String thumb = (thumbnailOverrides != null && thumbnailOverrides.containsKey(i))
                        ? thumbnailOverrides.get(i)
                        : recipe.getThumbnailUrl();
                obj.put("thumbnailUrl", nonNull(thumb));
                obj.put("videoPlaybackPosition", recipe.getVideoPlaybackPosition());
                JSONArray labelArray = new JSONArray();
                for (String labelName : RecipeLabelUtil.normalizeNames(recipe.getLabelNames())) {
                    labelArray.put(labelName);
                }
                obj.put("labels", labelArray);
                recipesArray.put(obj);
            }
        }

        JSONArray mealPlansArray = new JSONArray();
        if (bundle != null) {
            for (MealPlanEntity plan : bundle.mealPlans) {
                JSONObject obj = new JSONObject();
                obj.put("dayOfWeek", nonNull(plan.getDayOfWeek()));
                obj.put("mealType", nonNull(plan.getMealType()));
                obj.put("weekStartDate", nonNull(plan.getWeekStartDate()));
                obj.put("recipeId", plan.getRecipeId());
                obj.put("recipeName", nonNull(plan.getRecipeName()));
                mealPlansArray.put(obj);
            }
        }

        JSONArray groceryArray = new JSONArray();
        if (bundle != null) {
            for (GroceryItemEntity item : bundle.groceryItems) {
                JSONObject obj = new JSONObject();
                obj.put("name", nonNull(item.getName()));
                obj.put("source", nonNull(item.getSource()));
                obj.put("isPurchased", item.isPurchased());
                groceryArray.put(obj);
            }
        }

        JSONArray pantryArray = new JSONArray();
        if (bundle != null) {
            for (PantryItemEntity item : bundle.pantryItems) {
                JSONObject obj = new JSONObject();
                obj.put("name", nonNull(item.getName()));
                obj.put("quantity", nonNull(item.getQuantity()));
                obj.put("isAvailable", item.isAvailable());
                if (item.getExpiryDateMillis() != null) {
                    obj.put("expiryDateMillis", item.getExpiryDateMillis());
                }
                String threshold = bundle.stockThresholds.get(item);
                if (PantryStock.parseLimit(threshold) != null) {
                    obj.put("stockThreshold", threshold);
                }
                pantryArray.put(obj);
            }
        }

        JSONObject root = new JSONObject();
        root.put("version", BACKUP_VERSION);
        root.put("appName", "Annapurna");
        root.put("recipes", recipesArray);
        root.put("mealPlans", mealPlansArray);
        root.put("groceryItems", groceryArray);
        root.put("pantryItems", pantryArray);
        JSONArray labelsArray = new JSONArray();
        java.util.LinkedHashSet<String> allLabelNames = new java.util.LinkedHashSet<>();
        if (bundle != null) {
            for (RecipeLabelEntity label : bundle.labels) {
                String n = RecipeLabelUtil.normalizeName(label != null ? label.getName() : null);
                if (!n.isEmpty()) allLabelNames.add(n);
            }
            for (RecipeEntity recipe : bundle.recipes) {
                allLabelNames.addAll(RecipeLabelUtil.normalizeNames(recipe.getLabelNames()));
            }
        }
        for (String n : allLabelNames) labelsArray.put(n);
        root.put("labels", labelsArray);
        return root.toString(2);
    }

    public static List<RecipeEntity> parseRecipesFromJsonString(String rawJson) throws JSONException {
        return parseBackupBundleFromJsonString(rawJson).recipes;
    }

    // Android org.json accepts unquoted keys and trailing content. Require
    // one complete JSON document before decoding the backup.
    private static void checkJsonDocument(String json) throws JSONException {
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.skipValue();
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new JSONException("Unexpected content after backup");
            }
        } catch (IOException | IllegalStateException e) {
            throw new JSONException("Malformed backup JSON");
        }
    }

    private static String textField(JSONObject record, String key) throws JSONException {
        Object value = record.opt(key);
        if (value == null) return "";
        if (!(value instanceof String)) throw new JSONException("Expected text for " + key);
        return ((String) value).trim();
    }

    private static JSONArray optionalArray(JSONObject record, String key) throws JSONException {
        return record.has(key) ? record.getJSONArray(key) : null;
    }

    public static BackupBundle parseBackupBundleFromJsonString(String rawJson) throws JSONException {
        BackupBundle bundle = new BackupBundle();
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return bundle;
        }

        String trimmed = rawJson.trim();
        checkJsonDocument(trimmed);
        JSONArray recipesArray;
        JSONObject root = null;
        if (trimmed.startsWith("[")) {
            recipesArray = new JSONArray(trimmed);
        } else {
            root = new JSONObject(trimmed);
            recipesArray = root.getJSONArray("recipes");
        }

        for (int i = 0; i < recipesArray.length(); i++) {
            JSONObject obj = recipesArray.getJSONObject(i);
            String name = textField(obj, "name");
            String chef = textField(obj, "chef");
            if (chef.isEmpty()) {
                chef = textField(obj, "chefName");
            }
            String category = obj.optString("category", "Main Course").trim();
            if (category.isEmpty()) {
                category = "Main Course";
            }

            if (!name.isEmpty() && !chef.isEmpty()) {
                String rawVideoPath = obj.optString("videoPath", "");
                String canonicalVideoPath = LinkParserUtil.normalizeWebUrl(rawVideoPath);
                // Store the canonical form; keep the original if it is not a recognised
                // web link so a restore never silently drops a saved path.
                RecipeEntity recipe = new RecipeEntity(name, chef, category,
                        canonicalVideoPath.isEmpty() ? rawVideoPath : canonicalVideoPath);
                recipe.setSecretTip(obj.optString("secretTip", ""));
                recipe.setOccasion(obj.optString("occasion", ""));
                recipe.setCookingNotes(obj.optString("cookingNotes", ""));
                recipe.setIngredients(obj.optString("ingredients", ""));
                recipe.setInstructions(obj.optString("instructions", ""));
                recipe.setCalories(obj.optString("calories", ""));
                recipe.setProtein(obj.optString("protein", ""));
                recipe.setCarbs(obj.optString("carbs", ""));
                recipe.setFats(obj.optString("fats", ""));
                recipe.setFiber(obj.optString("fiber", ""));
                recipe.setSugar(obj.optString("sugar", ""));
                recipe.setSodium(obj.optString("sodium", ""));
                recipe.setSaturatedFat(obj.optString("saturatedFat", ""));
                recipe.setServingWeightGrams(obj.optString("servingWeightGrams", ""));
                recipe.setNutritionSource(obj.optString("nutritionSource", ""));
                recipe.setSourceLanguage(obj.optString("sourceLanguage", ""));
                recipe.setOriginalName(obj.optString("originalName", ""));
                recipe.setOriginalIngredients(obj.optString("originalIngredients", ""));
                recipe.setOriginalInstructions(obj.optString("originalInstructions", ""));
                recipe.setCookware(obj.optString("cookware", ""));
                recipe.setDietaryTags(obj.optString("dietaryTags", ""));
                recipe.setYieldText(obj.optString("yieldText", ""));
                recipe.setIntroSkipSeconds(obj.optInt("introSkipSeconds", 0));
        recipe.setCookCount(obj.optInt("cookCount", 0));
        recipe.setLastCookedAtMillis(obj.optLong("lastCookedAtMillis", 0L));
        recipe.setUpdatedAtMillis(obj.optLong("updatedAtMillis", 0L));
                recipe.setPrepTimeMinutes(obj.optInt("prepTimeMinutes", 0));
                recipe.setCookTimeMinutes(obj.optInt("cookTimeMinutes", 0));
                recipe.setDifficulty(obj.optString("difficulty", ""));
                recipe.setServings(obj.optInt("servings", RecipeScalerUtil.DEFAULT_BASE_SERVINGS));
                recipe.setFavorite(obj.optBoolean("isFavorite", false));
                String source = obj.optString("videoSource", "");
                recipe.setVideoSource(source.isEmpty() ? LinkParserUtil.detectSource(recipe.getVideoPath()) : source);
                recipe.setThumbnailUrl(obj.optString("thumbnailUrl", ""));
                recipe.setVideoPlaybackPosition(obj.optLong("videoPlaybackPosition", 0L));
                recipe.setLabelNames(parseLabelNames(optionalArray(obj, "labels")));
                int sourceId = obj.optInt("recipeId", 0);
                if (sourceId > 0 && bundle.recipesBySourceId.put(sourceId, recipe) != null) {
                    throw new JSONException("Duplicate backup recipe ID");
                }
                bundle.recipes.add(recipe);
            } else {
                throw new JSONException("Missing recipe name or chef");
            }
        }

        if (root != null) {
            JSONArray mealPlansArray = optionalArray(root, "mealPlans");
            if (mealPlansArray != null) {
                for (int i = 0; i < mealPlansArray.length(); i++) {
                    JSONObject obj = mealPlansArray.getJSONObject(i);
                    String day = obj.optString("dayOfWeek", "").trim();
                    String mealType = obj.optString("mealType", "").trim();
                    String weekStartDate = MealPlanWeekUtil.normalizeWeekStartDate(obj.optString(
                            "weekStartDate", ""));
                    String recipeName = obj.optString("recipeName", "").trim();
                    int recipeId = obj.optInt("recipeId", 0);
                    if (!day.isEmpty() && !mealType.isEmpty() && !recipeName.isEmpty()
                            && !weekStartDate.isEmpty()) {
                        bundle.mealPlans.add(new MealPlanEntity(
                                weekStartDate, day, mealType, recipeId, recipeName));
                    } else {
                      throw new JSONException("Incomplete meal plan");
                    }
                }
            }

            JSONArray groceryArray = optionalArray(root, "groceryItems");
            if (groceryArray != null) {
                for (int i = 0; i < groceryArray.length(); i++) {
                    JSONObject obj = groceryArray.getJSONObject(i);
                    String name = textField(obj, "name");
                    String source = obj.optString("source", "").trim();
                    if (!name.isEmpty()) {
                        GroceryItemEntity item = new GroceryItemEntity(name, source);
                        item.setPurchased(obj.optBoolean("isPurchased", false));
                        bundle.groceryItems.add(item);
                    } else {
                        throw new JSONException("Missing grocery item name");
                    }
                }
            }

            for (String labelName : parseLabelNames(optionalArray(root, "labels"))) {
                bundle.labels.add(new RecipeLabelEntity(labelName));
            }

            JSONArray pantryArray = optionalArray(root, "pantryItems");
            if (pantryArray != null) {
                for (int i = 0; i < pantryArray.length(); i++) {
                    JSONObject obj = pantryArray.getJSONObject(i);
                    String name = textField(obj, "name");
                    String quantity = obj.optString("quantity", "In Stock").trim();
                    if (!name.isEmpty()) {
                        PantryItemEntity item = new PantryItemEntity(name, quantity);
                        item.setAvailable(obj.optBoolean("isAvailable", true));
                        long expiryDateMillis = obj.optLong("expiryDateMillis", 0L);
                        if (expiryDateMillis > 0L) {
                            item.setExpiryDateMillis(expiryDateMillis);
                        }
                        bundle.pantryItems.add(item);
                        String threshold = obj.optString("stockThreshold", "").trim();
                        if (PantryStock.parseLimit(threshold) != null) {
                            bundle.stockThresholds.put(item, threshold);
                        }
                    } else {
                        throw new JSONException("Missing pantry item name");
                    }
                }
            }
        }

        return bundle;
    }

    /** Accepts label entries as plain strings or {"name": "..."} objects; old backups have none. */
    static List<String> parseLabelNames(JSONArray array) throws JSONException {
        List<String> names = new ArrayList<>();
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                Object item = array.opt(i);
                String name = item instanceof JSONObject
                        ? textField((JSONObject) item, "name")
                        : item instanceof String ? ((String) item).trim() : "";
                if (name.isEmpty()) throw new JSONException("Missing label name");
                names.add(name);
            }
        }
        return RecipeLabelUtil.normalizeNames(names);
    }

    public static List<RecipeEntity> deduplicateNewRecipes(List<RecipeEntity> existing, List<RecipeEntity> incoming) {
        Set<String> seenKeys = new HashSet<>();
        if (existing != null) {
            for (RecipeEntity r : existing) {
                seenKeys.add(recipeDedupKey(r));
            }
        }
        return deduplicateIncoming(seenKeys, incoming);
    }

    static List<RecipeEntity> deduplicateByIdentity(List<RecipeDao.RecipeIdentity> existing,
                                                     List<RecipeEntity> incoming) {
        Set<String> seenKeys = new HashSet<>();
        for (RecipeDao.RecipeIdentity r : existing) seenKeys.add(recipeDedupKey(r.name, r.chef));
        return deduplicateIncoming(seenKeys, incoming);
    }

    private static List<RecipeEntity> deduplicateIncoming(Set<String> seenKeys, List<RecipeEntity> incoming) {
        List<RecipeEntity> unique = new ArrayList<>();
        if (incoming != null) {
            for (RecipeEntity r : incoming) {
                String key = recipeDedupKey(r);
                if (seenKeys.add(key)) {
                    unique.add(r);
                }
            }
        }
        return unique;
    }

    /**
     * Restore children only after parent recipes exist. Newer backups carry a source ID
     * per recipe; older ones can be mapped only by an unambiguous recipe name.
     */
    static void restoreMealPlans(AppDatabase db, BackupBundle bundle,
                                 List<RecipeDao.RecipeIdentity> existing, List<RecipeEntity> inserted,
                                 Map<String, Integer> recipeIdsByKey) {
        Map<String, Integer> idsByName = new HashMap<>();
        for (RecipeDao.RecipeIdentity recipe : existing) addUniqueRecipeName(idsByName, recipe.name, recipe.id);
        for (RecipeEntity recipe : inserted) addUniqueRecipeName(idsByName, recipe.getName(), recipe.getId());
        db.runInTransaction(() -> {
            MealPlanDao dao = db.mealPlanDao();
            for (MealPlanEntity plan : bundle.mealPlans) {
                if (dao.getMealPlan(plan.getWeekStartDate(), plan.getDayOfWeek(), plan.getMealType()) != null) continue;
                Integer targetId;
                if (!bundle.recipesBySourceId.isEmpty()) {
                    RecipeEntity source = bundle.recipesBySourceId.get(plan.getRecipeId());
                    targetId = source == null ? null
                            : recipeIdsByKey.get(recipeDedupKeyForRestore(source));
                } else {
                    String name = plan.getRecipeName() == null ? ""
                            : plan.getRecipeName().trim().toLowerCase(Locale.ROOT);
                    targetId = idsByName.get(name);
                }
                // Never trust a numeric ID from a different database, nor restore an orphan.
                if (targetId != null && targetId > 0) {
                    dao.insertIfRecipeExists(new MealPlanEntity(plan.getWeekStartDate(), plan.getDayOfWeek(),
                            plan.getMealType(), targetId, plan.getRecipeName()));
                }
            }
        });
    }

    static void addUniqueRecipeNameForRestore(Map<String, Integer> idsByName, String recipeName, int id) {
        addUniqueRecipeName(idsByName, recipeName, id);
    }

    private static void addUniqueRecipeName(Map<String, Integer> idsByName, String recipeName, int id) {
        if (recipeName == null) return;
        String name = recipeName.trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty()) return;
        Integer previous = idsByName.putIfAbsent(name, id);
        if (previous != null && previous != id) idsByName.put(name, 0);
    }

    static String recipeDedupKeyForRestore(RecipeEntity r) { return recipeDedupKey(r); }

    static String recipeDedupKeyForRestore(RecipeDao.RecipeIdentity r) {
        return recipeDedupKey(r.name, r.chef);
    }

    private static String recipeDedupKey(RecipeEntity r) {
        return recipeDedupKey(r.getName(), r.getChef());
    }

    private static String recipeDedupKey(String recipeName, String chefName) {
        String name = recipeName != null ? recipeName.trim().toLowerCase(Locale.ROOT) : "";
        String chef = chefName != null ? chefName.trim().toLowerCase(Locale.ROOT) : "";
        return name + "|" + chef;
    }

    private static void logDuration(String operation, long startTime) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, operation + " took "
                    + (SystemClock.elapsedRealtime() - startTime) + " ms");
        }
    }

    private static String nonNull(String value) {
        return value != null ? value : "";
    }
}