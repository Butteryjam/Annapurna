// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.util.Locale;

/**
 * Pure validation for extras arriving through the exported share targets
 * (AddRecipeActivity and GroceryListActivity). Anything another app can
 * send is untrusted: the MIME type must match exactly rather than by
 * substring, shared streams must come through a content provider, and
 * text and stream sizes are capped before any parsing or decoding work.
 */
public final class SharedIntentValidator {

    /** Hard cap on EXTRA_TEXT; longer shares are rejected, not parsed. */
    public static final int MAX_SHARED_TEXT_CHARS = 256_000;

    /** Cap on a shared receipt image or PDF when its size is known. */
    public static final long MAX_SHARED_STREAM_BYTES = 25L * 1024L * 1024L;

    private SharedIntentValidator() {
    }

    /**
     * Lowercases a MIME type, strips parameters such as charset, and
     * returns an empty string when it is not a well formed type/subtype.
     */
    public static String normalizeMime(String mime) {
        if (mime == null) return "";
        String normalized = mime.trim().toLowerCase(Locale.ROOT);
        int params = normalized.indexOf(';');
        if (params >= 0) {
            normalized = normalized.substring(0, params).trim();
        }
        int slash = normalized.indexOf('/');
        if (slash <= 0 || slash != normalized.lastIndexOf('/')
                || slash == normalized.length() - 1) {
            return "";
        }
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '/' || c == '-' || c == '.' || c == '+'
                    || c == '_' || c == '*';
            if (!ok) return "";
        }
        return normalized;
    }

    /** MIME types AddRecipeActivity declares in its intent filters. */
    public static boolean isAddRecipeShareMime(String mime) {
        String normalized = normalizeMime(mime);
        return "text/plain".equals(normalized)
                || "text/html".equals(normalized)
                || "application/octet-stream".equals(normalized);
    }

    /** MIME types GroceryListActivity declares: a concrete image or PDF. */
    public static boolean isGroceryShareMime(String mime) {
        return isConcreteImageMime(mime) || isPdfMime(mime);
    }

    public static boolean isConcreteImageMime(String mime) {
        String normalized = normalizeMime(mime);
        return normalized.startsWith("image/")
                && normalized.length() > "image/".length()
                && !normalized.contains("*");
    }

    public static boolean isPdfMime(String mime) {
        return "application/pdf".equals(normalizeMime(mime));
    }

    /**
     * Only content provider streams are accepted. A file scheme URI from
     * another app could point at private storage or arbitrary paths.
     */
    public static boolean isAllowedStreamScheme(String scheme) {
        return scheme != null && "content".equalsIgnoreCase(scheme.trim());
    }

    public static boolean isSharedTextWithinLimit(CharSequence text) {
        return text == null || text.length() <= MAX_SHARED_TEXT_CHARS;
    }

    /**
     * A negative size means the provider did not report one, in which
     * case decoding bounds still apply downstream. A reported empty or
     * oversized stream is rejected before decoding.
     */
    public static boolean isSharedStreamSizeWithinLimit(long sizeBytes) {
        return sizeBytes < 0 || (sizeBytes > 0 && sizeBytes <= MAX_SHARED_STREAM_BYTES);
    }

    /**
     * Best effort stream size from the provider, or -1 when unknown.
     * Never throws for a hostile or broken provider.
     */
    public static long queryStreamSizeBytes(Context context, Uri uri) {
        if (context == null || uri == null) return -1L;
        try (Cursor cursor = context.getContentResolver().query(
                uri, new String[] {OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (index >= 0 && !cursor.isNull(index)) {
                    return cursor.getLong(index);
                }
            }
        } catch (Exception ignored) {
            // Unknown size: downstream decode bounds still apply.
        }
        return -1L;
    }

    /**
     * The recipe id extra is only honoured for internal navigation. An
     * exported share intent must not be able to open an existing recipe
     * for editing by attaching an id to a SEND action.
     */
    public static boolean shouldHonorRecipeIdExtra(String action) {
        return !"android.intent.action.SEND".equals(action)
                && !"android.intent.action.SEND_MULTIPLE".equals(action);
    }
}
