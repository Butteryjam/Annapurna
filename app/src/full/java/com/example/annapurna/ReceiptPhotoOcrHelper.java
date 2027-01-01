// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.ExifInterface;
import android.net.Uri;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Fully offline receipt, bill, and PDF invoice OCR helper backed by bundled
 * ML Kit Text Recognition. Supports EXIF plus manual rotation, normalized
 * cropping, local shadow removal, contrast level presets, exposure/blur/tilt
 * diagnostics, cancellation tokens, spatial multi column row reconstruction,
 * persistent preview file storage, and multi page PDF rendering.
 */
@SuppressLint("ExifInterface") // API 24+ InputStream overload; avoids adding new AndroidX dependency
public final class ReceiptPhotoOcrHelper {

    private static final int MAX_DIMENSION_PX = 2048;
    private static final int MIN_DIMENSION_PX = 80;
    private static final int MAX_PDF_PAGES = 3;
    private static final long MAX_SOURCE_PIXELS = 80_000_000L;

    /** Configurable scan pipeline options for re scanning or crop/rotate passes. */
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

    /** Diagnostic metadata returned alongside recognized receipt text. */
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
     * Loads, rotates, crops, enhances, checks quality, and runs OCR off
     * the main thread. The returned Future cancels queued work and flips
     * the scan token, so running work stops at its next check and no
     * late callback is delivered after cancellation.
     */
    public static Future<?> recognizeTextFromUri(
            Context context,
            Uri imageUri,
            ScanOptions options,
            Executor executor,
            Callback callback) {
        final ScanOptions opts = withToken(options);
        if (context == null || imageUri == null || callback == null || executor == null) {
            return completedFuture(opts);
        }
        Context appCtx = context.getApplicationContext();
        FutureTask<Void> task = new FutureTask<Void>(() -> {
            Bitmap original = null;
            Bitmap rotated = null;
            Bitmap cropped = null;
            Bitmap enhanced = null;
            try {
                if (opts.isCancelled()) return null;
                int exifDeg = readExifRotationDegrees(appCtx, imageUri);
                int totalDeg = (exifDeg + opts.extraRotationDegrees) % 360;

                original = decodeDownsampledBitmap(appCtx, imageUri, MAX_DIMENSION_PX);
                if (original == null) {
                    deliverError(opts, callback, new IllegalStateException("Could not decode image"));
                    return null;
                }
                if (original.getWidth() < MIN_DIMENSION_PX || original.getHeight() < MIN_DIMENSION_PX) {
                    safeRecycle(original);
                    original = null;
                    deliverError(opts, callback, new IllegalArgumentException("Image resolution too small for receipt OCR"));
                    return null;
                }
                if (opts.isCancelled()) {
                    safeRecycle(original);
                    return null;
                }

                rotated = ReceiptImageProcessorUtil.rotateDegrees(original, totalDeg);
                if (rotated != original) safeRecycle(original);
                original = null;

                cropped = opts.cropRect != null
                        ? ReceiptImageProcessorUtil.cropNormalized(rotated, opts.cropRect)
                        : rotated;
                if (cropped != rotated) safeRecycle(rotated);
                rotated = null;

                ReceiptImageProcessorUtil.ImageQualityReport quality =
                        ReceiptImageProcessorUtil.analyzeQuality(cropped);

                Bitmap shadowLifted = opts.removeShadows
                        ? ReceiptImageProcessorUtil.removeShadows(cropped)
                        : cropped;
                enhanced = applyContrastPreset(shadowLifted, opts.contrastPreset);
                if (shadowLifted != cropped) safeRecycle(shadowLifted);

                Bitmap previewThumb = createPreviewThumbnail(cropped, 420);
                String previewPath = savePreviewThumbnail(appCtx, previewThumb);

                if (opts.isCancelled()) {
                    safeRecycle(cropped);
                    safeRecycle(enhanced);
                    safeRecycle(previewThumb);
                    return null;
                }

                final Bitmap enhancedRef = enhanced;
                final Bitmap fallbackRef = cropped;
                enhanced = null;
                cropped = null;

                TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
                runPass(recognizer, enhancedRef, false, totalDeg, fallbackRef,
                        previewThumb, previewPath, quality, opts, callback);
            } catch (OutOfMemoryError oom) {
                AppLog.warn("ReceiptOcr", "OOM preparing receipt image, retrying smaller", oom);
                safeRecycle(original);
                safeRecycle(rotated);
                safeRecycle(cropped);
                safeRecycle(enhanced);
                trySmallRetry(appCtx, imageUri, opts, callback);
            } catch (Exception e) {
                AppLog.warn("ReceiptOcr", "Failed preparing receipt image for OCR", e);
                safeRecycle(original);
                safeRecycle(rotated);
                safeRecycle(cropped);
                safeRecycle(enhanced);
                deliverError(opts, callback, e);
            }
            return null;
        });
        executor.execute(task);
        return new CancellableFuture<>(task, opts.cancelled);
    }

    /** #7 Renders digital PDF invoice pages via PdfRenderer and runs offline OCR across pages. */
    public static Future<?> recognizePdfFromUri(
            Context context,
            Uri pdfUri,
            ScanOptions options,
            Executor executor,
            Callback callback) {
        final ScanOptions opts = withToken(options);
        if (context == null || pdfUri == null || callback == null || executor == null) {
            return completedFuture(opts);
        }
        Context appCtx = context.getApplicationContext();
        FutureTask<Void> task = new FutureTask<Void>(() -> {
            List<Bitmap> pages = ReceiptImageProcessorUtil.renderPdfPagesForOcr(
                    appCtx, pdfUri, MAX_PDF_PAGES, 1800, opts.cancelled);
            if (pages.isEmpty()) {
                deliverError(opts, callback,
                        new IllegalStateException("Could not render PDF invoice"));
                return null;
            }
            if (opts.isCancelled()) {
                ReceiptImageProcessorUtil.recycleAll(pages);
                return null;
            }
            Bitmap previewThumb = createPreviewThumbnail(pages.get(0), 420);
            String previewPath = savePreviewThumbnail(appCtx, previewThumb);
            TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            runPdfPageSequence(recognizer, pages, 0, new StringBuilder(), 0,
                    previewThumb, previewPath, opts, callback);
            return null;
        });
        executor.execute(task);
        return new CancellableFuture<>(task, opts.cancelled);
    }

    private static ScanOptions withToken(ScanOptions options) {
        ScanOptions opts = options != null ? options : new ScanOptions();
        if (opts.cancelled != null) return opts;
        return new ScanOptions(opts.extraRotationDegrees, opts.contrastPreset,
                opts.removeShadows, opts.cropRect, new AtomicBoolean(false));
    }

    private static Future<?> completedFuture(ScanOptions opts) {
        FutureTask<Void> task = new FutureTask<Void>(() -> null);
        task.run();
        return new CancellableFuture<>(task, opts.cancelled);
    }

    /** Late callback guard: nothing is delivered after cancellation. */
    private static void deliverError(ScanOptions opts, Callback callback, Exception error) {
        if (!opts.isCancelled()) {
            callback.onError(error);
        }
    }

    private static void deliverCompleted(
            ScanOptions opts, Callback callback, OcrScanResult result) {
        if (opts.isCancelled()) {
            safeRecycle(result.previewBitmap);
            return;
        }
        callback.onScanCompleted(result);
    }

    private static void runPdfPageSequence(
            TextRecognizer recognizer,
            List<Bitmap> pages,
            int index,
            StringBuilder combinedText,
            int totalLines,
            Bitmap previewThumb,
            String previewPath,
            ScanOptions opts,
            Callback callback) {
        if (opts.isCancelled()) {
            for (int i = index; i < pages.size(); i++) safeRecycle(pages.get(i));
            safeRecycle(previewThumb);
            recognizer.close();
            return;
        }
        if (index >= pages.size()) {
            recognizer.close();
            deliverCompleted(opts, callback, new OcrScanResult(
                    combinedText.toString(), totalLines, 0, false,
                    previewThumb, previewPath, null, 0.0, pages.size()));
            return;
        }
        Bitmap pageBmp = pages.get(index);
        recognizer.process(InputImage.fromBitmap(pageBmp, 0))
                .addOnSuccessListener(result -> {
                    String pageText = reconstructTextFromMlKit(result);
                    if (combinedText.length() > 0 && !pageText.isEmpty()) {
                        combinedText.append('\n');
                    }
                    combinedText.append(pageText);
                    int nextLines = totalLines + countLines(result);
                    safeRecycle(pageBmp);
                    runPdfPageSequence(recognizer, pages, index + 1, combinedText, nextLines,
                            previewThumb, previewPath, opts, callback);
                })
                .addOnFailureListener(err -> {
                    safeRecycle(pageBmp);
                    runPdfPageSequence(recognizer, pages, index + 1, combinedText, totalLines,
                            previewThumb, previewPath, opts, callback);
                });
    }

    private static void runPass(
            TextRecognizer recognizer,
            Bitmap bitmap,
            boolean isFallback,
            int rotationApplied,
            Bitmap fallbackBitmap,
            Bitmap previewThumb,
            String previewPath,
            ReceiptImageProcessorUtil.ImageQualityReport quality,
            ScanOptions opts,
            Callback callback) {
        if (opts.isCancelled()) {
            safeRecycle(bitmap);
            safeRecycle(fallbackBitmap);
            safeRecycle(previewThumb);
            recognizer.close();
            return;
        }
        InputImage inputImage = InputImage.fromBitmap(bitmap, 0);
        recognizer.process(inputImage)
                .addOnSuccessListener(result -> {
                    if (opts.isCancelled()) {
                        safeRecycle(bitmap);
                        safeRecycle(fallbackBitmap);
                        safeRecycle(previewThumb);
                        recognizer.close();
                        return;
                    }
                    String reconstructed = reconstructTextFromMlKit(result);
                    int lineCount = countLines(result);
                    double tilt = estimateTiltFromMlKit(result);
                    int parsedCount = BillTextParserUtil.parseBillText(reconstructed).size();

                    if (!isFallback && fallbackBitmap != null
                            && ReceiptOcrEnhancerUtil.isWeakOcrText(reconstructed, parsedCount)) {
                        safeRecycle(bitmap);
                        runPass(recognizer, fallbackBitmap, true, rotationApplied, null,
                                previewThumb, previewPath, quality, opts, callback);
                        return;
                    }

                    safeRecycle(bitmap);
                    safeRecycle(fallbackBitmap);
                    recognizer.close();
                    deliverCompleted(opts, callback, new OcrScanResult(
                            reconstructed, lineCount, rotationApplied, isFallback,
                            previewThumb, previewPath, quality, tilt, 1));
                })
                .addOnFailureListener(err -> {
                    AppLog.warn("ReceiptOcr", "ML Kit recognition failed (fallback=" + isFallback + ")", err);
                    safeRecycle(bitmap);
                    if (!isFallback && fallbackBitmap != null && !opts.isCancelled()) {
                        runPass(recognizer, fallbackBitmap, true, rotationApplied, null,
                                previewThumb, previewPath, quality, opts, callback);
                        return;
                    }
                    safeRecycle(fallbackBitmap);
                    safeRecycle(previewThumb);
                    recognizer.close();
                    deliverError(opts, callback, err);
                });
    }

    private static void trySmallRetry(
            Context context, Uri uri, ScanOptions opts, Callback callback) {
        if (opts.isCancelled()) return;
        Bitmap small = null;
        try {
            small = decodeDownsampledBitmap(context, uri, 1024);
            if (small == null) {
                deliverError(opts, callback, new IllegalStateException("Could not decode image"));
                return;
            }
            Bitmap preview = createPreviewThumbnail(small, 320);
            String previewPath = savePreviewThumbnail(context, preview);
            TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            runPass(recognizer, small, true, 0, null, preview, previewPath, null, opts, callback);
        } catch (Exception e) {
            safeRecycle(small);
            deliverError(opts, callback, e);
        }
    }

    private static String reconstructTextFromMlKit(Text result) {
        if (result == null) return "";
        List<ReceiptOcrEnhancerUtil.PositionedLine> positioned = new ArrayList<>();
        for (Text.TextBlock block : result.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Rect box = line.getBoundingBox();
                String txt = line.getText();
                if (box != null && !txt.trim().isEmpty()) {
                    positioned.add(new ReceiptOcrEnhancerUtil.PositionedLine(
                            txt, box.left, box.top, box.right, box.bottom));
                }
            }
        }
        String spatial = ReceiptOcrEnhancerUtil.reconstructSpatialRows(positioned);
        return !spatial.isEmpty() ? spatial : result.getText();
    }

    private static double estimateTiltFromMlKit(Text result) {
        if (result == null) return 0.0;
        List<double[]> angles = new ArrayList<>();
        for (Text.TextBlock block : result.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Point[] corners = line.getCornerPoints();
                if (corners != null && corners.length >= 2 && corners[0] != null && corners[1] != null) {
                    angles.add(new double[] {
                            ReceiptImageProcessorUtil.computeAngleDegrees(
                                    corners[0].x, corners[0].y, corners[1].x, corners[1].y)
                    });
                }
            }
        }
        return ReceiptImageProcessorUtil.estimateMedianTiltDegrees(angles);
    }

    private static int countLines(Text result) {
        if (result == null) return 0;
        int count = 0;
        for (Text.TextBlock block : result.getTextBlocks()) {
            count += block.getLines().size();
        }
        return count;
    }

    private static int readExifRotationDegrees(Context context, Uri uri) {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) return 0;
            ExifInterface exif = new ExifInterface(in);
            int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (Exception ignored) {
            return 0;
        }
    }

    private static Bitmap decodeDownsampledBitmap(Context context, Uri uri, int maxDim) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            BitmapFactory.decodeStream(in, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0
                || (long) bounds.outWidth * bounds.outHeight > MAX_SOURCE_PIXELS) {
            return null;
        }
        int sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDim);
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sampleSize;
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            return BitmapFactory.decodeStream(in, null, opts);
        }
    }

    static int computeInSampleSize(int width, int height, int maxDim) {
        int sample = 1;
        int longest = Math.max(width, height);
        while (longest / sample > maxDim) {
            sample *= 2;
        }
        return sample;
    }

    private static Bitmap applyContrastPreset(
            Bitmap source, ReceiptImageProcessorUtil.ContrastPreset preset) {
        Bitmap out = Bitmap.createBitmap(
                source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        paint.setColorFilter(new ColorMatrixColorFilter(
                ReceiptImageProcessorUtil.createContrastMatrix(preset)));
        canvas.drawBitmap(source, 0f, 0f, paint);
        return out;
    }

    private static Bitmap createPreviewThumbnail(Bitmap source, int maxEdge) {
        int w = source.getWidth();
        int h = source.getHeight();
        int longest = Math.max(w, h);
        if (longest <= maxEdge) {
            return source.copy(Bitmap.Config.RGB_565, false);
        }
        float scale = maxEdge / (float) longest;
        int tw = Math.max(1, Math.round(w * scale));
        int th = Math.max(1, Math.round(h * scale));
        return Bitmap.createScaledBitmap(source, tw, th, true);
    }

    private static String savePreviewThumbnail(Context context, Bitmap thumb) {
        try {
            File dir = new File(context.getCacheDir(), "shared_bundles");
            if (!dir.exists() && !dir.mkdirs()) return null;
            File out = new File(dir, "receipt_preview_last.jpg");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                thumb.compress(Bitmap.CompressFormat.JPEG, 78, fos);
            }
            return out.getAbsolutePath();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void safeRecycle(Bitmap bmp) {
        ReceiptImageProcessorUtil.safeRecycle(bmp);
    }
}
