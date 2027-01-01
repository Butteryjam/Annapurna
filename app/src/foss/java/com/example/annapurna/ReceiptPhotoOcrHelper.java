// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.net.Uri;

import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tracker free FOSS stub used when building with {@code -Pfoss=true}.
 * Photo and PDF OCR require bundled ML Kit binaries excluded from F-Droid builds;
 * callers gracefully keep manual and plain text bill import fully functional.
 */
public final class ReceiptPhotoOcrHelper {

    public static final class ScanOptions {
        public final int extraRotationDegrees;
        public final ReceiptImageProcessorUtil.ContrastPreset contrastPreset;
        public final boolean removeShadows;
        public final RectF cropRect;
        public final AtomicBoolean cancelled;

        public ScanOptions() {
            this(0, ReceiptImageProcessorUtil.ContrastPreset.MEDIUM, false, null, null);
        }

        public ScanOptions(
                int extraRotationDegrees,
                ReceiptImageProcessorUtil.ContrastPreset contrastPreset,
                boolean removeShadows,
                RectF cropRect,
                AtomicBoolean cancelled) {
            this.extraRotationDegrees = extraRotationDegrees;
            this.contrastPreset = contrastPreset != null
                    ? contrastPreset : ReceiptImageProcessorUtil.ContrastPreset.MEDIUM;
            this.removeShadows = removeShadows;
            this.cropRect = cropRect;
            this.cancelled = cancelled;
        }

        public boolean isCancelled() {
            return cancelled != null && cancelled.get();
        }
    }

    public static final class OcrScanResult {
        public final String text;
        public final int lineCount;
        public final int rotationApplied;
        public final boolean usedFallbackPass;
        public final Bitmap previewBitmap;
        public final String previewFilePath;
        public final ReceiptImageProcessorUtil.ImageQualityReport qualityReport;
        public final double tiltDegrees;
        public final int pagesProcessed;

        public OcrScanResult(
                String text,
                int lineCount,
                int rotationApplied,
                boolean usedFallbackPass,
                Bitmap previewBitmap) {
            this(text, lineCount, rotationApplied, usedFallbackPass, previewBitmap, null, null, 0.0, 1);
        }

        public OcrScanResult(
                String text,
                int lineCount,
                int rotationApplied,
                boolean usedFallbackPass,
                Bitmap previewBitmap,
                String previewFilePath,
                ReceiptImageProcessorUtil.ImageQualityReport qualityReport,
                double tiltDegrees,
                int pagesProcessed) {
            this.text = text != null ? text : "";
            this.lineCount = lineCount;
            this.rotationApplied = rotationApplied;
            this.usedFallbackPass = usedFallbackPass;
            this.previewBitmap = previewBitmap;
            this.previewFilePath = previewFilePath;
            this.qualityReport = qualityReport;
            this.tiltDegrees = tiltDegrees;
            this.pagesProcessed = Math.max(1, pagesProcessed);
        }
    }

    public interface Callback {
        void onTextRecognized(String rawText);
        void onError(Exception error);

        default void onScanCompleted(OcrScanResult result) {
            onTextRecognized(result != null ? result.text : "");
        }
    }

    private ReceiptPhotoOcrHelper() {
    }

    public static Future<?> recognizeTextFromUri(
            Context context, Uri imageUri, Executor executor, Callback callback) {
        return recognizeTextFromUri(context, imageUri, new ScanOptions(), executor, callback);
    }

    /**
     * Returns a Future for parity with the full build. A scan cancelled
     * through its token before this call delivers no late error callback.
     */
    public static Future<?> recognizeTextFromUri(
            Context context,
            Uri imageUri,
            ScanOptions options,
            Executor executor,
            Callback callback) {
        ScanOptions opts = options != null ? options : new ScanOptions();
        if (callback != null && !opts.isCancelled()) {
            callback.onError(new UnsupportedOperationException(
                    "Receipt photo OCR is disabled in the tracker free FOSS build. Use Paste bill text instead."));
        }
        return completedFuture(opts);
    }

    public static Future<?> recognizePdfFromUri(
            Context context,
            Uri pdfUri,
            ScanOptions options,
            Executor executor,
            Callback callback) {
        ScanOptions opts = options != null ? options : new ScanOptions();
        if (callback != null && !opts.isCancelled()) {
            callback.onError(new UnsupportedOperationException(
                    "PDF invoice OCR is disabled in the tracker free FOSS build. Use Paste bill text instead."));
        }
        return completedFuture(opts);
    }

    private static Future<?> completedFuture(ScanOptions opts) {
        FutureTask<Void> task = new FutureTask<Void>(() -> null);
        task.run();
        AtomicBoolean token = opts.cancelled != null ? opts.cancelled : new AtomicBoolean(false);
        return new CancellableFuture<>(task, token);
    }

    static int computeInSampleSize(int width, int height, int maxDim) {
        int sample = 1;
        int longest = Math.max(width, height);
        while (longest / sample > maxDim) {
            sample *= 2;
        }
        return sample;
    }
}
