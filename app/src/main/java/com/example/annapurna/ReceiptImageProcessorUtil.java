// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Offline image preprocessing helpers for receipt, bill, and PDF invoice OCR:
 * manual rotation, normalized cropping, exposure and blank frame analysis,
 * Laplacian blur estimation, local shadow removal, contrast level presets,
 * tilt estimation from line bounding boxes, and built in PdfRenderer support
 * (zero extra dependencies, API 24 compatible).
 */
public final class ReceiptImageProcessorUtil {

    private static final String TAG = "ReceiptPdf";

    public enum ContrastPreset {
        LOW(1.15f),
        MEDIUM(1.55f),
        HIGH(2.15f);

        public final float factor;

        ContrastPreset(float factor) {
            this.factor = factor;
        }
    }

    public enum ExposureStatus {
        OK,
        TOO_DARK,
        OVEREXPOSED,
        FLAT_BLANK
    }

    public static final class ImageQualityReport {
        public final ExposureStatus exposure;
        public final double meanLuminance;
        public final double luminanceStdDev;
        public final double sharpnessVariance;
        public final boolean likelyBlurry;

        public ImageQualityReport(
                @NonNull ExposureStatus exposure,
                double meanLuminance,
                double luminanceStdDev,
                double sharpnessVariance,
                boolean likelyBlurry) {
            this.exposure = exposure;
            this.meanLuminance = meanLuminance;
            this.luminanceStdDev = luminanceStdDev;
            this.sharpnessVariance = sharpnessVariance;
            this.likelyBlurry = likelyBlurry;
        }
    }

    /** Upper bound for one rendered PDF page edge, whatever the page size. */
    static final int MAX_PDF_PAGE_EDGE_PX = 2600;

    private ReceiptImageProcessorUtil() {
    }

    /** Recycles a bitmap once; null and already recycled bitmaps are ignored. */
    public static void safeRecycle(@Nullable Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    /** Recycles every bitmap in the list once and clears the list. */
    public static void recycleAll(@Nullable List<Bitmap> bitmaps) {
        if (bitmaps == null) return;
        for (Bitmap bitmap : bitmaps) {
            safeRecycle(bitmap);
        }
        bitmaps.clear();
    }

    /**
     * #2 Manual 90 degree rotation helper. A zero rotation returns the
     * source itself, so callers must only recycle the result when it is
     * not the same object as the source. No bitmap pool is used: pooled
     * reuse risks handing a recycled or stale bitmap to OCR.
     */
    @NonNull
    public static Bitmap rotateDegrees(@NonNull Bitmap source, int degrees) {
        int norm = ((degrees % 360) + 360) % 360;
        if (norm == 0) return source;
        Matrix matrix = new Matrix();
        matrix.postRotate(norm);
        return Bitmap.createBitmap(
                source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
    }

    /**
     * #1 Crops a bitmap using normalized [0..1] rectangle bounds safely.
     * A source too small to crop is returned as is; callers must only
     * recycle the result when it differs from the source.
     */
    @NonNull
    public static Bitmap cropNormalized(@NonNull Bitmap source, @NonNull RectF normRect) {
        int w = source.getWidth();
        int h = source.getHeight();
        if (w <= 2 || h <= 2) return source;
        int left = clampInt(Math.round(normRect.left * w), 0, w - 2);
        int top = clampInt(Math.round(normRect.top * h), 0, h - 2);
        int right = clampInt(Math.round(normRect.right * w), left + 2, w);
        int bottom = clampInt(Math.round(normRect.bottom * h), top + 2, h);
        int cropW = Math.max(1, right - left);
        int cropH = Math.max(1, bottom - top);
        return Bitmap.createBitmap(source, left, top, cropW, cropH);
    }

    /** #10 Builds a grayscale contrast ColorMatrix for LOW, MEDIUM, or HIGH presets. */
    @NonNull
    public static ColorMatrix createContrastMatrix(@NonNull ContrastPreset preset) {
        ColorMatrix grayscale = new ColorMatrix();
        grayscale.setSaturation(0f);
        float c = preset.factor;
        float translate = (-0.5f * c + 0.5f) * 255f;
        ColorMatrix boost = new ColorMatrix(new float[] {
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
        });
        grayscale.postConcat(boost);
        return grayscale;
    }

    /** #3 & #4 Evaluates luminance exposure and Laplacian edge variance on a small sample grid. */
    @NonNull
    public static ImageQualityReport analyzeQuality(@NonNull Bitmap bitmap) {
        int targetW = Math.min(180, Math.max(24, bitmap.getWidth()));
        int targetH = Math.min(240, Math.max(24, bitmap.getHeight()));
        Bitmap small = (bitmap.getWidth() > targetW || bitmap.getHeight() > targetH)
                ? Bitmap.createScaledBitmap(bitmap, targetW, targetH, false)
                : bitmap;
        try {
            int w = small.getWidth();
            int h = small.getHeight();
            int[] pixels = new int[w * h];
            small.getPixels(pixels, 0, w, 0, 0, w, h);
            double[] luma = new double[pixels.length];
            double sum = 0.0;
            for (int i = 0; i < pixels.length; i++) {
                int p = pixels[i];
                double y = 0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p);
                luma[i] = y;
                sum += y;
            }
            double mean = sum / Math.max(1, luma.length);
            double varSum = 0.0;
            for (double y : luma) {
                double d = y - mean;
                varSum += d * d;
            }
            double stdDev = Math.sqrt(varSum / Math.max(1, luma.length));

            // Fast discrete Laplacian variance for blur estimation
            double lapSum = 0.0;
            double lapSqSum = 0.0;
            int lapCount = 0;
            for (int y = 1; y < h - 1; y++) {
                int row = y * w;
                for (int x = 1; x < w - 1; x++) {
                    double lap = 4.0 * luma[row + x]
                            - luma[row + x - 1]
                            - luma[row + x + 1]
                            - luma[row - w + x]
                            - luma[row + w + x];
                    lapSum += lap;
                    lapSqSum += lap * lap;
                    lapCount++;
                }
            }
            double lapMean = lapCount > 0 ? lapSum / lapCount : 0.0;
            double lapVar = lapCount > 0 ? (lapSqSum / lapCount) - (lapMean * lapMean) : 0.0;

            ExposureStatus status;
            if (stdDev < 12.0) {
                status = ExposureStatus.FLAT_BLANK;
            } else if (mean < 45.0) {
                status = ExposureStatus.TOO_DARK;
            } else if (mean > 240.0) {
                status = ExposureStatus.OVEREXPOSED;
            } else {
                status = ExposureStatus.OK;
            }
            boolean blurry = stdDev >= 12.0 && lapVar < 90.0;
            return new ImageQualityReport(status, mean, stdDev, Math.max(0.0, lapVar), blurry);
        } finally {
            if (small != bitmap) {
                safeRecycle(small);
            }
        }
    }

    /** #5 Simple local background illumination normalization to lift hand shadows on thermal bills. */
    @NonNull
    public static Bitmap removeShadows(@NonNull Bitmap source) {
        int w = source.getWidth();
        int h = source.getHeight();
        int bgW = Math.max(8, w / 24);
        int bgH = Math.max(8, h / 24);
        Bitmap lowRes = null;
        Bitmap bgMap = null;
        try {
            lowRes = Bitmap.createScaledBitmap(source, bgW, bgH, true);
            bgMap = Bitmap.createScaledBitmap(lowRes, w, h, true);

            int[] srcPixels = new int[w * h];
            int[] bgPixels = new int[w * h];
            source.getPixels(srcPixels, 0, w, 0, 0, w, h);
            bgMap.getPixels(bgPixels, 0, w, 0, 0, w, h);

            for (int i = 0; i < srcPixels.length; i++) {
                int sp = srcPixels[i];
                int bp = bgPixels[i];
                int sr = Color.red(sp);
                int sg = Color.green(sp);
                int sb = Color.blue(sp);
                int bgLuma = Math.max(24, (Color.red(bp) * 3 + Color.green(bp) * 6 + Color.blue(bp)) / 10);
                int gray = (sr * 3 + sg * 6 + sb) / 10;
                int lifted = clampInt(Math.round((gray * 240f) / bgLuma), 0, 255);
                srcPixels[i] = Color.argb(255, lifted, lifted, lifted);
            }
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            out.setPixels(srcPixels, 0, w, 0, 0, w, h);
            return out;
        } finally {
            // createScaledBitmap may return its input when the size already
            // matches, so never recycle an alias of the source or of the
            // other intermediate.
            if (bgMap != lowRes && bgMap != source) {
                safeRecycle(bgMap);
            }
            if (lowRes != source) {
                safeRecycle(lowRes);
            }
        }
    }

    /** #11 Estimates dominant line tilt angle in degrees from text bounding corners (median angle). */
    public static double estimateMedianTiltDegrees(@Nullable List<double[]> lineAnglesDegrees) {
        if (lineAnglesDegrees == null || lineAnglesDegrees.isEmpty()) return 0.0;
        List<Double> vals = new ArrayList<>();
        for (double[] pair : lineAnglesDegrees) {
            if (pair != null && pair.length >= 1 && !Double.isNaN(pair[0])) {
                vals.add(pair[0]);
            }
        }
        if (vals.isEmpty()) return 0.0;
        Collections.sort(vals);
        return vals.get(vals.size() / 2);
    }

    /** #11 Pure geometry helper computing signed tilt angle in degrees between two corners. */
    public static double computeAngleDegrees(float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        if (Math.abs(dx) < 1f) return 0.0;
        return Math.toDegrees(Math.atan2(dy, dx));
    }

    /** #7 Renders up to maxPages pages from a PDF invoice Uri using built in PdfRenderer. */
    @NonNull
    public static List<Bitmap> renderPdfPagesForOcr(
            @NonNull Context context, @NonNull Uri pdfUri, int maxPages, int maxWidthPx) {
        return renderPdfPagesForOcr(context, pdfUri, maxPages, maxWidthPx, null);
    }

    /**
     * Token aware variant. Cancellation is checked before each page;
     * pages rendered so far are recycled and an empty list is returned,
     * so a cancelled render never hands bitmaps to a late callback.
     * Page bitmap edges are capped so a huge page cannot allocate an
     * unbounded bitmap.
     */
    @NonNull
    public static List<Bitmap> renderPdfPagesForOcr(
            @NonNull Context context, @NonNull Uri pdfUri, int maxPages, int maxWidthPx,
            @Nullable AtomicBoolean cancelled) {
        List<Bitmap> pages = new ArrayList<>();
        ParcelFileDescriptor pfd = null;
        PdfRenderer renderer = null;
        try {
            pfd = context.getContentResolver().openFileDescriptor(pdfUri, "r");
            if (pfd == null) return pages;
            renderer = new PdfRenderer(pfd);
            int limit = Math.min(Math.max(1, maxPages), renderer.getPageCount());
            for (int i = 0; i < limit; i++) {
                if (cancelled != null && cancelled.get()) {
                    recycleAll(pages);
                    return pages;
                }
                PdfRenderer.Page page = renderer.openPage(i);
                try {
                    int pw = page.getWidth();
                    int ph = page.getHeight();
                    float scale = pw > 0 ? Math.min(2.5f, Math.max(1.2f, maxWidthPx / (float) pw)) : 1.5f;
                    int bw = Math.min(MAX_PDF_PAGE_EDGE_PX, Math.max(100, Math.round(pw * scale)));
                    int bh = Math.min(MAX_PDF_PAGE_EDGE_PX, Math.max(100, Math.round(ph * scale)));
                    Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                    bmp.eraseColor(Color.WHITE);
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    pages.add(bmp);
                } finally {
                    page.close();
                }
            }
            if (cancelled != null && cancelled.get()) {
                recycleAll(pages);
            }
        } catch (Exception e) {
            AppLog.warn(TAG, "Failed rendering PDF invoice pages", e);
            recycleAll(pages);
        } finally {
            if (renderer != null) {
                try {
                    renderer.close();
                } catch (Exception ignored) {
                }
            }
            if (pfd != null) {
                try {
                    pfd.close();
                } catch (Exception ignored) {
                }
            }
        }
        return pages;
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
