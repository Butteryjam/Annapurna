// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;
import java.util.UUID;

/**
 * Downloads an imported video thumbnail into app private storage so the
 * recipe keeps its picture offline and after signed CDN links expire.
 * Validates URI safety (SSRF/port/userinfo), redirect downgrades, and image
 * magic bytes before persisting. Returns null on any failure.
 */
public final class RemoteThumbnailSaver {

    private static final String TAG = "RemoteThumbnailSaver";
    static final long MAX_THUMBNAIL_BYTES = 5L * 1024L * 1024L;

    private RemoteThumbnailSaver() {
    }

    public static boolean isRemoteThumbnail(String url) {
        if (url == null) return false;
        return ImportNetworkUtil.isAllowedRemoteUrl(url.trim());
    }

    /** Extension for an image content type, or null when not an image we accept. */
    static String extensionForContentType(String contentType) {
        if (contentType == null) return null;
        String type = contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        switch (type) {
            case "image/jpeg":
            case "image/jpg":
                return ".jpg";
            case "image/png":
                return ".png";
            case "image/webp":
                return ".webp";
            case "image/gif":
                return ".gif";
            default:
                return null;
        }
    }

    /** Resolves safe extension purely from image magic bytes, never blindly defaulting to .jpg. */
    static String resolveSafeExtension(byte[] data) {
        if (data == null || data.length == 0) return null;
        return ImportNetworkUtil.detectExtensionFromMagicBytes(data, data.length);
    }

    /** Blocking download. Call off the main thread. */
    public static String saveThumbnailLocally(Context context, String remoteUrl) {
        if (context == null || !isRemoteThumbnail(remoteUrl)) return null;
        File destFile = null;
        try {
            ImportNetworkUtil.RawResponse response = ImportNetworkUtil.fetchBytes(
                    remoteUrl.trim(),
                    (int) MAX_THUMBNAIL_BYTES,
                    "Mozilla/5.0 (Android) Annapurna",
                    null,
                    false,
                    null
            );
            if (response.status != 200 || response.bytes.length == 0) return null;
            String ext = resolveSafeExtension(response.bytes);
            if (ext == null) return null;

            File dir = new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS);
            if (!dir.exists() && !dir.mkdirs()) return null;
            String uniqueName = "thumb_" + System.currentTimeMillis() + "_"
                    + UUID.randomUUID().toString().substring(0, 8) + ext;
            destFile = new File(dir, uniqueName);
            try (FileOutputStream out = new FileOutputStream(destFile)) {
                out.write(response.bytes);
                out.flush();
            }
            return Uri.fromFile(destFile).toString();
        } catch (Exception e) {
            AppLog.warn(TAG, "Failed saving remote thumbnail", e);
            if (destFile != null && destFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                destFile.delete();
            }
            return null;
        }
    }
}
