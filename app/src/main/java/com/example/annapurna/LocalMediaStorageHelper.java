// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Copies picked user media into app-private storage with declared and streamed size guards.
 */
public final class LocalMediaStorageHelper {

    private static final String TAG = "LocalMediaStorage";
    public static final long MAX_LOCAL_VIDEO_COPY_BYTES = 250L * 1024L * 1024L;
    public static final long MAX_LOCAL_PHOTO_COPY_BYTES = 25L * 1024L * 1024L;

    private LocalMediaStorageHelper() {
    }

    /**
     * Copies {@code sourceUri} into {@code context.getFilesDir()/folderName/} if it is within {@code maxBytes}.
     *
     * @return file URI string on success, or {@code null} when unreadable or oversized.
     */
    public static String copyUriToPrivateMediaFile(
            Context context,
            Uri sourceUri,
            String folderName,
            String filePrefix,
            String defaultExt,
            long maxBytes
    ) {
        if (context == null || sourceUri == null || folderName == null || filePrefix == null) {
            return null;
        }
        ContentResolver resolver = context.getContentResolver();
        try {
            long declaredSize = queryOpenableSize(resolver, sourceUri);
            if (declaredSize > maxBytes) {
                return null;
            }
            String mimeType = resolver.getType(sourceUri);
            String ext = mimeType != null
                    ? MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
                    : null;
            String safeExt = (ext != null && !ext.isEmpty()) ? "." + ext : defaultExt;

            File dir = new File(context.getFilesDir(), folderName);
            if (!dir.exists() && !dir.mkdirs()) {
                return null;
            }
            File destFile = new File(dir, filePrefix + System.currentTimeMillis() + safeExt);
            if (copyUriToFile(resolver, sourceUri, destFile, maxBytes)) {
                return Uri.fromFile(destFile).toString();
            }
        } catch (Exception e) {
            AppLog.warn(TAG, "Failed saving local media copy", e);
        }
        return null;
    }

    private static long queryOpenableSize(ContentResolver resolver, Uri sourceUri) {
        try (Cursor cursor = resolver.query(
                sourceUri,
                new String[]{OpenableColumns.SIZE},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    return cursor.getLong(sizeIdx);
                }
            }
        } catch (Exception e) {
            AppLog.warn(TAG, "Failed querying openable media size", e);
        }
        return -1L;
    }

    private static boolean copyUriToFile(
            ContentResolver resolver,
            Uri sourceUri,
            File destFile,
            long maxBytes
    ) throws Exception {
        long copied = 0L;
        boolean exceededCap = false;
        try (InputStream in = resolver.openInputStream(sourceUri);
             FileOutputStream out = new FileOutputStream(destFile)) {
            if (in != null) {
                byte[] buf = new byte[16 * 1024];
                int read;
                while ((read = in.read(buf)) != -1) {
                    copied += read;
                    if (copied > maxBytes) {
                        exceededCap = true;
                        break;
                    }
                    out.write(buf, 0, read);
                }
                out.flush();
            }
        }
        if (exceededCap || copied == 0L) {
            if (destFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                destFile.delete();
            }
            return false;
        }
        return true;
    }
}
