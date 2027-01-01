// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Full featured receipt, bill text, PDF invoice, and QR payload scanner UI
 * helper. Includes interactive crop, 90 degree rotation, contrast presets,
 * shadow lift, cancellable progress dialog, multi page stitching, brand noise
 * stripping, alias learning, confidence dots, suspicious price warnings,
 * combo splitters, review filter pills, inline item add/edit/remove, expiry
 * date detection, custom category shelf life overrides, scan history log,
 * offline privacy note, batch Undo Snackbar, and grocery list auto check off.
 */
public final class ReceiptScannerDialogHelper {

    /** Most photos one batch scan will read, one after another. */
    public static final int MAX_BATCH_PHOTOS = 10;

    public interface ScanActions {
        void onPickPhoto();

        /** Batch multi photo pick; hosts without it keep single pick only. */
        default void onPickMultiplePhotos() {
        }
        void onTakePhoto();
        void onPickPdf();
        void onAddPage();
        void onRescanWithOptions(ReceiptPhotoOcrHelper.ScanOptions options);
        void onPantryUpdated();
    }

    private enum ReviewFilter {
        ALL, NEW, DUP, NON_FOOD, CHECK
    }

    private ReceiptScannerDialogHelper() {
    }

    /** Shows the entry dialog for photo, camera, PDF, clipboard paste, history, or shelf life. */
    public static void showEntryDialog(
            @NonNull Activity activity,
            @Nullable String prefillText,
            @Nullable Bitmap previewThumb,
            @Nullable String previewFilePath,
            @Nullable String diagnosticNote,
            boolean showWeakQualityBanner,
            @NonNull AppDatabase db,
            @NonNull ExecutorService diskExecutor,
            @NonNull ScanActions actions) {
        if (activity.isFinishing() || activity.isDestroyed()) return;

        float d = activity.getResources().getDisplayMetrics().density;
        int pad = (int) (16 * d);
        Bitmap resolvedThumb = (previewThumb != null && !previewThumb.isRecycled())
                ? previewThumb : loadThumbFromPath(previewFilePath);

        final ReceiptImageProcessorUtil.ContrastPreset[] contrastState =
                new ReceiptImageProcessorUtil.ContrastPreset[] {
                        ReceiptImageProcessorUtil.ContrastPreset.MEDIUM
                };
        final int[] extraRotation = new int[] {0};

        ScrollView scroll = new ScrollView(activity);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);

        if (resolvedThumb != null && !resolvedThumb.isRecycled()) {
            ImageView preview = new ImageView(activity);
            preview.setImageBitmap(resolvedThumb);
            preview.setAdjustViewBounds(true);
            preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
            preview.setMaxHeight((int) (170 * d));
            preview.setContentDescription(activity.getString(R.string.bill_import_dialog_title));
            container.addView(preview);

            LinearLayout imgTools = new LinearLayout(activity);
            imgTools.setOrientation(LinearLayout.HORIZONTAL);
            imgTools.setGravity(Gravity.CENTER_VERTICAL);
            MaterialButton btnRotate = makeOutlinedButton(activity, R.string.receipt_pro_rotate_90);
            MaterialButton btnCrop = makeOutlinedButton(activity, R.string.receipt_pro_crop);
            MaterialButton btnContrast = makeOutlinedButton(activity, R.string.receipt_pro_contrast_format);
            btnContrast.setText(activity.getString(R.string.receipt_pro_contrast_format, contrastState[0].name()));
            imgTools.addView(btnRotate);
            imgTools.addView(btnCrop);
            imgTools.addView(btnContrast);
            container.addView(imgTools);

            btnRotate.setOnClickListener(v -> {
                extraRotation[0] = (extraRotation[0] + 90) % 360;
                actions.onRescanWithOptions(new ReceiptPhotoOcrHelper.ScanOptions(
                        extraRotation[0], contrastState[0], false, null, new AtomicBoolean(false)));
            });
            btnCrop.setOnClickListener(v ->
                    showCropDialog(activity, resolvedThumb, normRect ->
                            actions.onRescanWithOptions(new ReceiptPhotoOcrHelper.ScanOptions(
                                    extraRotation[0], contrastState[0], true, normRect, new AtomicBoolean(false)))));
            btnContrast.setOnClickListener(v -> {
                ReceiptImageProcessorUtil.ContrastPreset[] all = ReceiptImageProcessorUtil.ContrastPreset.values();
                contrastState[0] = all[(contrastState[0].ordinal() + 1) % all.length];
                btnContrast.setText(activity.getString(R.string.receipt_pro_contrast_format, contrastState[0].name()));
            });
        }

        TextView tip = new TextView(activity);
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tip.setPadding(0, (int) (6 * d), 0, (int) (6 * d));
        if (showWeakQualityBanner) {
            tip.setText(R.string.receipt_scan_weak_quality);
            tip.setTextColor(activity.getColor(R.color.error));
        } else if (diagnosticNote != null && !diagnosticNote.isEmpty()) {
            tip.setText(diagnosticNote);
        } else {
            tip.setText(R.string.receipt_scan_status_tip);
        }
        container.addView(tip);

        LinearLayout actionRow = new LinearLayout(activity);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);
        MaterialButton btnPick = makeOutlinedButton(activity, R.string.bill_import_scan_photo);
        MaterialButton btnCamera = makeOutlinedButton(activity, R.string.bill_import_take_photo);
        MaterialButton btnPdf = makeOutlinedButton(activity, R.string.receipt_pro_pick_pdf);
        MaterialButton btnPaste = makeOutlinedButton(activity, R.string.receipt_scan_paste_btn);
        actionRow.addView(btnPick);
        actionRow.addView(btnCamera);
        actionRow.addView(btnPdf);
        actionRow.addView(btnPaste);
        container.addView(actionRow);

        LinearLayout utilRow = new LinearLayout(activity);
        utilRow.setOrientation(LinearLayout.HORIZONTAL);
        utilRow.setGravity(Gravity.CENTER_VERTICAL);
        MaterialButton btnBatch = makeOutlinedButton(activity, R.string.receipt_batch_pick_btn);
        MaterialButton btnHistory = makeOutlinedButton(activity, R.string.receipt_pro_history);
        MaterialButton btnShelfLife = makeOutlinedButton(activity, R.string.receipt_pro_shelf_life);
        CheckBox cbStripBrands = new CheckBox(activity);
        cbStripBrands.setText(R.string.receipt_pro_strip_brands);
        cbStripBrands.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        utilRow.addView(btnBatch);
        utilRow.addView(btnHistory);
        utilRow.addView(btnShelfLife);
        container.addView(utilRow);
        container.addView(cbStripBrands);

        CheckBox cbLiftShadows = new CheckBox(activity);
        cbLiftShadows.setText(R.string.receipt_pro_shadow_lift);
        cbLiftShadows.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        container.addView(cbLiftShadows);

        TextView label = new TextView(activity);
        label.setText(R.string.receipt_scan_raw_text_label);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        label.setPadding(0, (int) (8 * d), 0, (int) (4 * d));
        container.addView(label);

        EditText billInput = new EditText(activity);
        billInput.setHint(R.string.bill_import_hint);
        billInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        billInput.setMinLines(4);
        billInput.setMaxLines(9);
        billInput.setGravity(Gravity.TOP | Gravity.START);
        if (prefillText != null) {
            billInput.setText(prefillText);
            billInput.setSelection(billInput.getText().length());
        }
        container.addView(billInput);

        TextView privacy = new TextView(activity);
        privacy.setText(R.string.receipt_pro_privacy_note);
        privacy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        privacy.setPadding(0, (int) (6 * d), 0, (int) (4 * d));
        container.addView(privacy);

        scroll.addView(container);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.bill_import_dialog_title)
                .setView(scroll)
                .setPositiveButton(R.string.bill_import_parse_btn, (dlg, which) -> {
                    String raw = billInput.getText() != null ? billInput.getText().toString() : "";
                    handleRawInput(activity, raw, resolvedThumb, previewFilePath,
                            diagnosticNote, cbStripBrands.isChecked(), db, diskExecutor, actions);
                })
                .setNegativeButton(R.string.action_cancel, null)
                .create();

        btnPick.setOnClickListener(v -> {
            dialog.dismiss();
            actions.onPickPhoto();
        });
        btnCamera.setOnClickListener(v -> {
            dialog.dismiss();
            actions.onTakePhoto();
        });
        btnPdf.setOnClickListener(v -> {
            dialog.dismiss();
            actions.onPickPdf();
        });
        btnPaste.setOnClickListener(v -> {
            String clip = readClipboardText(activity);
            if (clip.isEmpty()) {
                Toast.makeText(activity, R.string.receipt_scan_clipboard_empty, Toast.LENGTH_SHORT).show();
            } else {
                billInput.setText(clip);
                billInput.setSelection(clip.length());
            }
        });
        btnBatch.setOnClickListener(v -> {
            dialog.dismiss();
            actions.onPickMultiplePhotos();
        });
        btnHistory.setOnClickListener(v -> showHistoryDialog(activity));
        btnShelfLife.setOnClickListener(v -> showCategoryShelfLifeDialog(activity));
        dialog.show();
    }

    /** #1 Interactive draggable crop dialog using ReceiptCropOverlayView. */
    private static void showCropDialog(
            @NonNull Activity activity,
            @NonNull Bitmap sourceThumb,
            @NonNull CropCallback callback) {
        float d = activity.getResources().getDisplayMetrics().density;
        FrameLayout frame = new FrameLayout(activity);
        int height = (int) (340 * d);
        frame.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height));

        ImageView img = new ImageView(activity);
        img.setImageBitmap(sourceThumb);
        img.setScaleType(ImageView.ScaleType.FIT_XY);
        img.setContentDescription(activity.getString(R.string.receipt_pro_crop));
        frame.addView(img, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height));

        ReceiptCropOverlayView overlay = new ReceiptCropOverlayView(activity);
        frame.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height));

        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.receipt_pro_crop)
                .setView(frame)
                .setPositiveButton(android.R.string.ok, (d1, w) -> callback.onCropped(overlay.getNormalizedCropRect()))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private interface CropCallback {
        void onCropped(@NonNull RectF normRect);
    }

    /** #12 Shows a cancellable indeterminate scanning dialog while offline OCR runs. */
    @NonNull
    public static AlertDialog showScanningProgressDialog(
            @NonNull Activity activity, @Nullable AtomicBoolean cancelToken) {
        float d = activity.getResources().getDisplayMetrics().density;
        int pad = (int) (20 * d);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(pad, pad, pad, pad);

        ProgressBar progress = new ProgressBar(activity);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                (int) (36 * d), (int) (36 * d));
        pbLp.setMarginEnd((int) (16 * d));
        progress.setLayoutParams(pbLp);
        row.addView(progress);

        LinearLayout textCol = new LinearLayout(activity);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(activity);
        title.setText(R.string.bill_import_scanning_toast);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        title.setTypeface(null, Typeface.BOLD);
        TextView status = new TextView(activity);
        status.setText(R.string.receipt_scan_status_scanning);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        textCol.addView(title);
        textCol.addView(status);
        row.addView(textCol);

        AlertDialog dlg = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.bill_import_dialog_title)
                .setView(row)
                .setNegativeButton(R.string.action_cancel, (d1, w) -> {
                    if (cancelToken != null) cancelToken.set(true);
                })
                .setCancelable(true)
                .create();
        dlg.setOnCancelListener(d1 -> {
            if (cancelToken != null) cancelToken.set(true);
        });
        dlg.show();
        return dlg;
    }

    /** Processes OCR output (image or PDF) and routes into the rich review dialog. */
    public static void handleOcrResult(
            @NonNull Activity activity,
            @NonNull ReceiptPhotoOcrHelper.OcrScanResult result,
            @Nullable List<BillTextParserUtil.ParsedBillItem> stitchedBase,
            @NonNull AppDatabase db,
            @NonNull ExecutorService diskExecutor,
            @NonNull ScanActions actions) {
        StringBuilder diag = new StringBuilder();
        ReceiptOcrEnhancerUtil.ReceiptMeta meta = ReceiptOcrEnhancerUtil.extractReceiptMeta(result.text);
        ReceiptAdvancedParserUtil.StoreTemplate template =
                ReceiptAdvancedParserUtil.detectStoreTemplate(result.text);
        List<BillTextParserUtil.ParsedBillItem> parsedNow = BillTextParserUtil.parseBillText(
                result.text, false, ReceiptAdvancedParserUtil.loadLearnedAliases(activity));
        List<BillTextParserUtil.ParsedBillItem> combined = stitchedBase != null
                ? ReceiptAdvancedParserUtil.mergeMultiPhotoBillItems(stitchedBase, parsedNow)
                : parsedNow;

        diag.append(activity.getString(R.string.receipt_scan_meta_format, combined.size(), result.lineCount));
        if (result.pagesProcessed > 1) {
            diag.append(" · ").append(activity.getString(R.string.receipt_pro_pages_format, result.pagesProcessed));
        }
        if (result.rotationApplied > 0) {
            diag.append(" · ").append(activity.getString(R.string.receipt_scan_meta_rotated, result.rotationApplied));
        }
        if (result.usedFallbackPass) {
            diag.append(" · ").append(activity.getString(R.string.receipt_scan_meta_fallback));
        }
        if (template != ReceiptAdvancedParserUtil.StoreTemplate.GENERIC) {
            diag.append("\n").append(activity.getString(R.string.receipt_pro_store_template, template.name()));
        }
        if (!meta.storeName.isEmpty() || !meta.dateText.isEmpty()) {
            diag.append("\n").append(activity.getString(
                    R.string.receipt_scan_meta_store_format,
                    meta.storeName.isEmpty() ? "Receipt" : meta.storeName,
                    meta.dateText.isEmpty() ? "" : meta.dateText).trim());
        }
        if (result.qualityReport != null) {
            if (result.qualityReport.exposure == ReceiptImageProcessorUtil.ExposureStatus.TOO_DARK) {
                diag.append("\n").append(activity.getString(R.string.receipt_pro_warn_dark));
            }
            if (result.qualityReport.likelyBlurry) {
                diag.append("\n").append(activity.getString(R.string.receipt_pro_warn_blur));
            }
        }
        if (Math.abs(result.tiltDegrees) >= 8.0) {
            diag.append("\n").append(activity.getString(
                    R.string.receipt_pro_warn_tilt, Math.abs(result.tiltDegrees)));
        }
        Long printedExp = ReceiptAdvancedParserUtil.extractPackageExpiryMillis(
                result.text, System.currentTimeMillis());
        if (printedExp != null) {
            diag.append("\n").append(activity.getString(
                    R.string.receipt_pro_exp_detected,
                    DateFormat.getDateInstance(DateFormat.MEDIUM, LanguageHelper.effectiveLocale(activity))
                            .format(new Date(printedExp))));
        }

        handleRawInputWithItems(activity, result.text, result.previewBitmap,
                result.previewFilePath, diag.toString(), combined, meta, db, diskExecutor, actions);
    }


    /**
     * Caps a multi pick selection at {@link #MAX_BATCH_PHOTOS}, dropping
     * nulls and repeats while keeping pick order.
     */
    static <T> List<T> capBatchSelection(List<T> selected) {
        List<T> out = new ArrayList<>();
        if (selected != null) {
            for (T item : selected) {
                if (item != null && !out.contains(item)) {
                    out.add(item);
                    if (out.size() >= MAX_BATCH_PHOTOS) break;
                }
            }
        }
        return out;
    }

    /** Folds per photo parsed items into one combined review list. */
    static List<BillTextParserUtil.ParsedBillItem> mergeBatchItems(
            List<List<BillTextParserUtil.ParsedBillItem>> perPhotoItems) {
        List<BillTextParserUtil.ParsedBillItem> combined = new ArrayList<>();
        if (perPhotoItems != null) {
            for (List<BillTextParserUtil.ParsedBillItem> items : perPhotoItems) {
                combined = ReceiptAdvancedParserUtil.mergeMultiPhotoBillItems(combined, items);
            }
        }
        return combined;
    }

    /**
     * Combined review for a batch scan: items already merged across photos,
     * with a diagnostic line saying how many photos were read. When no
     * photo produced items the entry dialog returns with the paste path,
     * which is also what the FOSS build lands on, since its OCR stub
     * reports every photo as unreadable.
     */
    public static void handleBatchOcrResults(
            @NonNull Activity activity,
            @NonNull List<BillTextParserUtil.ParsedBillItem> combinedItems,
            @Nullable String combinedRawText,
            @Nullable Bitmap previewThumb,
            @Nullable String previewFilePath,
            int photosRead,
            int photosFailed,
            @NonNull AppDatabase db,
            @NonNull ExecutorService diskExecutor,
            @NonNull ScanActions actions) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        StringBuilder diag = new StringBuilder(activity.getString(
                R.string.receipt_batch_diag_format, combinedItems.size(), photosRead));
        if (photosFailed > 0) {
            diag.append("\n").append(activity.getString(
                    R.string.receipt_batch_failed_format, photosFailed));
        }
        ReceiptOcrEnhancerUtil.ReceiptMeta meta =
                ReceiptOcrEnhancerUtil.extractReceiptMeta(combinedRawText);
        handleRawInputWithItems(activity, combinedRawText, previewThumb, previewFilePath,
                diag.toString(), combinedItems, meta, db, diskExecutor, actions);
    }

    public static void handleRawInput(
            @NonNull Activity activity,
            @Nullable String rawInput,
            @Nullable Bitmap previewThumb,
            @Nullable String previewFilePath,
            @Nullable String diagnosticNote,
            boolean stripBrands,
            @NonNull AppDatabase db,
            @NonNull ExecutorService diskExecutor,
            @NonNull ScanActions actions) {
        OcrImportHelper.ReceiptImportResult res = OcrImportHelper.parseReceiptOrPayload(rawInput);

        if (res.payload.type == ReceiptOcrEnhancerUtil.PayloadType.UPI_PAYMENT_QR) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.receipt_scan_qr_upi_title)
                    .setMessage(R.string.receipt_scan_qr_upi_msg)
                    .setPositiveButton(R.string.receipt_scan_retake_btn, (d, w) -> actions.onTakePhoto())
                    .setNeutralButton(R.string.bill_import_scan_photo, (d, w) -> actions.onPickPhoto())
                    .setNegativeButton(R.string.action_close, null)
                    .show();
            return;
        }
        if (res.payload.type == ReceiptOcrEnhancerUtil.PayloadType.BARCODE_ONLY) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.receipt_scan_qr_barcode_title)
                    .setMessage(activity.getString(
                            R.string.receipt_scan_qr_barcode_msg, res.payload.extractedDetail))
                    .setPositiveButton(R.string.receipt_scan_retake_btn, (d, w) -> actions.onTakePhoto())
                    .setNegativeButton(R.string.action_close, null)
                    .show();
            return;
        }
        if (res.payload.type == ReceiptOcrEnhancerUtil.PayloadType.INVOICE_URL_QR) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.receipt_scan_qr_url_title)
                    .setMessage(activity.getString(
                            R.string.receipt_scan_qr_url_msg, res.payload.extractedDetail))
                    .setPositiveButton(R.string.receipt_scan_paste_btn, (d, w) ->
                            showEntryDialog(activity, readClipboardText(activity), previewThumb,
                                    previewFilePath, diagnosticNote, false, db, diskExecutor, actions))
                    .setNegativeButton(R.string.action_close, null)
                    .show();
            return;
        }

        List<BillTextParserUtil.ParsedBillItem> enhanced = BillTextParserUtil.parseBillText(
                rawInput, stripBrands, ReceiptAdvancedParserUtil.loadLearnedAliases(activity));
        handleRawInputWithItems(activity, rawInput, previewThumb, previewFilePath,
                diagnosticNote, enhanced, res.meta, db, diskExecutor, actions);
    }

    private static void handleRawInputWithItems(
            @NonNull Activity activity,
            @Nullable String rawInput,
            @Nullable Bitmap previewThumb,
            @Nullable String previewFilePath,
            @Nullable String diagnosticNote,
            @NonNull List<BillTextParserUtil.ParsedBillItem> items,
            @NonNull ReceiptOcrEnhancerUtil.ReceiptMeta meta,
            @NonNull AppDatabase db,
            @NonNull ExecutorService diskExecutor,
            @NonNull ScanActions actions) {
        if (items.isEmpty()) {
            Toast.makeText(activity, R.string.bill_import_none_found, Toast.LENGTH_SHORT).show();
            showEntryDialog(activity, rawInput, previewThumb, previewFilePath,
                    diagnosticNote, true, db, diskExecutor, actions);
            return;
        }

        // Apply custom category shelf life overrides (#33)
        Map<String, Integer> overrides = ReceiptAdvancedParserUtil.loadAllCategoryShelfLifeDays(activity);
        List<BillTextParserUtil.ParsedBillItem> adjusted = new ArrayList<>();
        for (BillTextParserUtil.ParsedBillItem it : items) {
            Integer customDays = overrides.get(it.category);
            if (customDays != null && !it.nonFood) {
                adjusted.add(it.withUpdates(it.name, it.quantity, customDays));
            } else {
                adjusted.add(it);
            }
        }

        diskExecutor.execute(() -> {
            List<PantryItemEntity> existing = db.pantryDao().getAllPantryItemsList();
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                showReviewDialog(activity, rawInput, previewThumb, previewFilePath,
                        diagnosticNote, adjusted, meta, existing, db, diskExecutor, actions);
            });
        });
    }

    private static void showReviewDialog(
            @NonNull Activity activity,
            @Nullable String rawInput,
            @Nullable Bitmap previewThumb,
            @Nullable String previewFilePath,
            @Nullable String diagnosticNote,
            @NonNull List<BillTextParserUtil.ParsedBillItem> initialItems,
            @NonNull ReceiptOcrEnhancerUtil.ReceiptMeta meta,
            @NonNull List<PantryItemEntity> existingPantry,
            @NonNull AppDatabase db,
            @NonNull ExecutorService diskExecutor,
            @NonNull ScanActions actions) {
        List<BillTextParserUtil.ParsedBillItem> working = new ArrayList<>(initialItems);
        List<Boolean> checked = new ArrayList<>();
        List<Boolean> isDup = new ArrayList<>();
        Map<String, PantryItemEntity> existingMap = new HashMap<>();
        for (PantryItemEntity p : existingPantry) {
            if (p != null && p.getName() != null) {
                existingMap.put(p.getName().trim().toLowerCase(Locale.ROOT), p);
            }
        }
        for (BillTextParserUtil.ParsedBillItem it : working) {
            boolean dup = existingMap.containsKey(it.name.trim().toLowerCase(Locale.ROOT))
                    || GroceryGroupingHelper.hasPantryDuplicate(existingPantry, it.name);
            isDup.add(dup);
            checked.add(!dup && !it.nonFood);
        }

        final ReviewFilter[] activeFilter = new ReviewFilter[] {ReviewFilter.ALL};
        float d = activity.getResources().getDisplayMetrics().density;
        int pad = (int) (14 * d);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad / 2, pad, pad / 2);

        Bitmap resolvedThumb = (previewThumb != null && !previewThumb.isRecycled())
                ? previewThumb : loadThumbFromPath(previewFilePath);
        if (resolvedThumb != null && !resolvedThumb.isRecycled()) {
            ImageView preview = new ImageView(activity);
            preview.setImageBitmap(resolvedThumb);
            preview.setAdjustViewBounds(true);
            preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
            preview.setMaxHeight((int) (120 * d));
            preview.setContentDescription(activity.getString(R.string.bill_import_select_title));
            root.addView(preview);
        }

        TextView summary = new TextView(activity);
        summary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        summary.setPadding(0, (int) (6 * d), 0, (int) (6 * d));
        summary.setText(diagnosticNote != null && !diagnosticNote.isEmpty()
                ? diagnosticNote
                : activity.getString(R.string.receipt_scan_meta_format, working.size(), meta.lineCount));
        root.addView(summary);

        // #32 Filter pills strip
        HorizontalScrollView filterScroll = new HorizontalScrollView(activity);
        filterScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filterRow = new LinearLayout(activity);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterScroll.addView(filterRow);
        root.addView(filterScroll);

        LinearLayout controlRow = new LinearLayout(activity);
        controlRow.setOrientation(LinearLayout.HORIZONTAL);
        controlRow.setGravity(Gravity.CENTER_VERTICAL);
        MaterialButton btnSelectAll = makeOutlinedButton(activity, R.string.receipt_scan_select_all);
        MaterialButton btnClearAll = makeOutlinedButton(activity, R.string.receipt_scan_clear_all);
        MaterialButton btnAddItem = makeOutlinedButton(activity, R.string.receipt_pro_add_item);
        MaterialButton btnEditText = makeOutlinedButton(activity, R.string.receipt_scan_reparse_btn);
        controlRow.addView(btnSelectAll);
        controlRow.addView(btnClearAll);
        controlRow.addView(btnAddItem);
        controlRow.addView(btnEditText);
        root.addView(controlRow);

        LinearLayout itemsBox = new LinearLayout(activity);
        itemsBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(itemsBox);

        Runnable[] rebuildRows = new Runnable[1];
        int[] filterLabels = new int[] {
                R.string.receipt_pro_filter_all,
                R.string.receipt_pro_filter_new,
                R.string.receipt_pro_filter_dup,
                R.string.receipt_pro_filter_nonfood,
                R.string.receipt_pro_filter_check
        };
        ReviewFilter[] filterVals = ReviewFilter.values();
        for (int f = 0; f < filterVals.length; f++) {
            final ReviewFilter target = filterVals[f];
            MaterialButton chip = new MaterialButton(
                    activity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            chip.setText(filterLabels[f]);
            chip.setMinWidth(0);
            chip.setMinimumWidth(0);
            chip.setMinHeight((int) (40 * d));
            chip.setPadding((int) (10 * d), 0, (int) (10 * d), 0);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd((int) (4 * d));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                activeFilter[0] = target;
                rebuildRows[0].run();
            });
            filterRow.addView(chip);
        }

        rebuildRows[0] = () -> {
            itemsBox.removeAllViews();
            for (int i = 0; i < working.size(); i++) {
                final int idx = i;
                BillTextParserUtil.ParsedBillItem item = working.get(i);
                boolean dup = isDup.get(i);
                ReceiptAdvancedParserUtil.ConfidenceLevel conf =
                        ReceiptAdvancedParserUtil.scoreItemConfidence(item);
                if (!matchesFilter(activeFilter[0], dup, item.nonFood, conf)) continue;

                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, (int) (4 * d), 0, (int) (4 * d));

                CheckBox cb = new CheckBox(activity);
                cb.setChecked(checked.get(i));
                cb.setOnCheckedChangeListener((btn, isChecked) -> checked.set(idx, isChecked));

                String normQty = ReceiptAdvancedParserUtil.normalizeWeightOrCount(item.quantity);
                String dot = conf == ReceiptAdvancedParserUtil.ConfidenceLevel.HIGH ? "● "
                        : (conf == ReceiptAdvancedParserUtil.ConfidenceLevel.MEDIUM ? "◐ " : "○ ");
                StringBuilder title = new StringBuilder(dot).append(item.name).append(" · ").append(normQty);
                if (item.suggestedExpiryDays > 0) {
                    title.append(" · ").append(activity.getString(
                            R.string.receipt_scan_badge_expiry_days, item.suggestedExpiryDays));
                }

                StringBuilder badges = new StringBuilder(item.category);
                if (dup) {
                    badges.append(" · ").append(activity.getString(R.string.receipt_scan_badge_in_pantry));
                }
                if (item.nonFood) {
                    badges.append(" · ").append(activity.getString(R.string.receipt_scan_badge_non_food));
                }
                if (ReceiptAdvancedParserUtil.isSuspiciousPrice(item.name, item.price)) {
                    badges.append(" · ").append(activity.getString(R.string.receipt_pro_warn_price, item.price));
                }

                LinearLayout textCol = new LinearLayout(activity);
                textCol.setOrientation(LinearLayout.VERTICAL);
                textCol.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView tvName = new TextView(activity);
                tvName.setText(title.toString());
                tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                tvName.setTypeface(null, Typeface.BOLD);
                TextView tvMeta = new TextView(activity);
                tvMeta.setText(badges.toString());
                tvMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                if (conf == ReceiptAdvancedParserUtil.ConfidenceLevel.LOW) {
                    tvMeta.setTextColor(activity.getColor(R.color.error));
                }
                textCol.addView(tvName);
                textCol.addView(tvMeta);
                textCol.setOnClickListener(v -> cb.toggle());

                // #25 Combo split hint
                List<String> comboParts = ReceiptAdvancedParserUtil.suggestComboSplit(item.name);
                if (comboParts.size() >= 2) {
                    MaterialButton btnSplit = makeCompactButton(activity, R.string.receipt_pro_split_combo);
                    btnSplit.setOnClickListener(v -> {
                        working.remove(idx);
                        checked.remove(idx);
                        isDup.remove(idx);
                        for (int k = 0; k < comboParts.size(); k++) {
                            BillTextParserUtil.ParsedBillItem part =
                                    new BillTextParserUtil.ParsedBillItem(comboParts.get(k), "");
                            working.add(idx + k, part);
                            boolean pDup = existingMap.containsKey(part.name.toLowerCase(Locale.ROOT));
                            isDup.add(idx + k, pDup);
                            checked.add(idx + k, !pDup);
                        }
                        rebuildRows[0].run();
                    });
                    textCol.addView(btnSplit);
                }

                MaterialButton btnEdit = makeCompactButton(activity, R.string.receipt_scan_edit_btn);
                btnEdit.setOnClickListener(v -> showInlineItemEditor(activity, item, updated -> {
                    if (!item.name.equalsIgnoreCase(updated.name)) {
                        ReceiptAdvancedParserUtil.saveLearnedAlias(activity, item.name, updated.name);
                    }
                    working.set(idx, updated);
                    isDup.set(idx, existingMap.containsKey(updated.name.trim().toLowerCase(Locale.ROOT))
                            || GroceryGroupingHelper.hasPantryDuplicate(existingPantry, updated.name));
                    rebuildRows[0].run();
                }));

                MaterialButton btnRemove = makeCompactButton(activity, R.string.receipt_pro_remove);
                btnRemove.setOnClickListener(v -> {
                    working.remove(idx);
                    checked.remove(idx);
                    isDup.remove(idx);
                    rebuildRows[0].run();
                });

                row.addView(cb);
                row.addView(textCol);
                row.addView(btnEdit);
                row.addView(btnRemove);
                itemsBox.addView(row);
            }
        };
        rebuildRows[0].run();

        CheckBox cbUpdateDupes = new CheckBox(activity);
        cbUpdateDupes.setText(R.string.receipt_scan_update_existing);
        cbUpdateDupes.setChecked(false);
        root.addView(cbUpdateDupes);

        CheckBox cbLogSpend = null;
        if (meta.grandTotal > 0.0) {
            cbLogSpend = new CheckBox(activity);
            cbLogSpend.setText(activity.getString(R.string.receipt_scan_log_spend_format, meta.grandTotal));
            cbLogSpend.setChecked(false);
            root.addView(cbLogSpend);
        }
        final CheckBox spendBoxRef = cbLogSpend;

        LinearLayout bottomRow = new LinearLayout(activity);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton btnAddPage = makeOutlinedButton(activity, R.string.receipt_pro_add_page);
        MaterialButton btnRetakeInline = makeOutlinedButton(activity, R.string.receipt_scan_retake_btn);
        bottomRow.addView(btnAddPage);
        bottomRow.addView(btnRetakeInline);
        root.addView(bottomRow);

        TextView privacy = new TextView(activity);
        privacy.setText(R.string.receipt_pro_privacy_note);
        privacy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        privacy.setPadding(0, (int) (6 * d), 0, 0);
        root.addView(privacy);

        scroll.addView(root);

        AlertDialog reviewDialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.bill_import_select_title)
                .setView(scroll)
                .setPositiveButton(R.string.bill_import_add_btn, (dlg, w) -> {
                    boolean updateExisting = cbUpdateDupes.isChecked();
                    boolean logSpend = spendBoxRef != null && spendBoxRef.isChecked();
                    saveSelectedItemsWithUndo(activity, working, checked, existingPantry, existingMap,
                            meta, updateExisting, logSpend, db, diskExecutor, actions);
                })
                .setNegativeButton(R.string.action_cancel, null)
                .create();

        btnSelectAll.setOnClickListener(v -> {
            for (int i = 0; i < checked.size(); i++) checked.set(i, true);
            rebuildRows[0].run();
        });
        btnClearAll.setOnClickListener(v -> {
            for (int i = 0; i < checked.size(); i++) checked.set(i, false);
            rebuildRows[0].run();
        });
        btnAddItem.setOnClickListener(v -> {
            BillTextParserUtil.ParsedBillItem blank = new BillTextParserUtil.ParsedBillItem("", "");
            showInlineItemEditor(activity, blank, addedItem -> {
                if (!addedItem.name.isEmpty()) {
                    working.add(0, addedItem);
                    boolean dup = existingMap.containsKey(addedItem.name.trim().toLowerCase(Locale.ROOT));
                    isDup.add(0, dup);
                    checked.add(0, true);
                    rebuildRows[0].run();
                }
            });
        });
        btnEditText.setOnClickListener(v -> {
            reviewDialog.dismiss();
            showEntryDialog(activity, rawInput, resolvedThumb, previewFilePath,
                    diagnosticNote, false, db, diskExecutor, actions);
        });
        btnAddPage.setOnClickListener(v -> {
            reviewDialog.dismiss();
            actions.onAddPage();
        });
        btnRetakeInline.setOnClickListener(v -> {
            reviewDialog.dismiss();
            actions.onTakePhoto();
        });
        reviewDialog.show();
    }

    private static boolean matchesFilter(
            ReviewFilter filter,
            boolean isDup,
            boolean nonFood,
            ReceiptAdvancedParserUtil.ConfidenceLevel conf) {
        switch (filter) {
            case NEW: return !isDup && !nonFood;
            case DUP: return isDup;
            case NON_FOOD: return nonFood;
            case CHECK: return conf != ReceiptAdvancedParserUtil.ConfidenceLevel.HIGH;
            case ALL:
            default: return true;
        }
    }

    private interface ItemUpdatedCallback {
        void onUpdated(BillTextParserUtil.ParsedBillItem updated);
    }

    private static void showInlineItemEditor(
            Context context,
            BillTextParserUtil.ParsedBillItem original,
            ItemUpdatedCallback callback) {
        float d = context.getResources().getDisplayMetrics().density;
        int pad = (int) (16 * d);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(context);
        etName.setHint(R.string.receipt_scan_hint_item_name);
        etName.setText(original.name);
        box.addView(etName);

        EditText etQty = new EditText(context);
        etQty.setHint(R.string.receipt_scan_hint_item_qty);
        etQty.setText(original.quantity.equals(GroceryGroupingHelper.PANTRY_IN_STOCK) ? "" : original.quantity);
        box.addView(etQty);

        EditText etExp = new EditText(context);
        etExp.setInputType(InputType.TYPE_CLASS_NUMBER);
        etExp.setHint(R.string.receipt_scan_hint_expiry_days);
        etExp.setText(String.valueOf(original.suggestedExpiryDays));
        box.addView(etExp);

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.receipt_scan_edit_item_title)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (dlg, w) -> {
                    String name = etName.getText() != null ? etName.getText().toString().trim() : original.name;
                    if (name.isEmpty()) name = original.name;
                    String qty = etQty.getText() != null ? etQty.getText().toString().trim() : original.quantity;
                    int exp = original.suggestedExpiryDays;
                    try {
                        String rawExp = etExp.getText() != null ? etExp.getText().toString().trim() : "";
                        exp = rawExp.isEmpty() ? 0 : Math.max(0, Math.min(730, Integer.parseInt(rawExp)));
                    } catch (NumberFormatException ignored) {
                    }
                    callback.onUpdated(original.withUpdates(name, qty, exp));
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private static void saveSelectedItemsWithUndo(
            Activity activity,
            List<BillTextParserUtil.ParsedBillItem> working,
            List<Boolean> checked,
            List<PantryItemEntity> existingPantry,
            Map<String, PantryItemEntity> existingMap,
            ReceiptOcrEnhancerUtil.ReceiptMeta meta,
            boolean updateExisting,
            boolean logSpend,
            AppDatabase db,
            ExecutorService diskExecutor,
            ScanActions actions) {
        long now = PantryExpiryUtil.startOfDayMillis(System.currentTimeMillis());
        diskExecutor.execute(() -> {
            List<PantryItemEntity> insertedEntities = new ArrayList<>();
            List<BillTextParserUtil.ParsedBillItem> savedBillItems = new ArrayList<>();
            int updated = 0;

            for (int i = 0; i < working.size(); i++) {
                if (!Boolean.TRUE.equals(checked.get(i))) continue;
                BillTextParserUtil.ParsedBillItem item = working.get(i);
                Long expiryMillis = item.suggestedExpiryDays > 0
                        ? (now + item.suggestedExpiryDays * PantryExpiryUtil.DAY_MILLIS)
                        : null;
                String key = item.name.trim().toLowerCase(Locale.ROOT);
                PantryItemEntity existing = existingMap.get(key);
                if (existing != null || GroceryGroupingHelper.hasPantryDuplicate(existingPantry, item.name)) {
                    if (updateExisting && existing != null) {
                        existing.setQuantity(item.quantity);
                        existing.setAvailable(true);
                        if (expiryMillis != null) {
                            existing.setExpiryDateMillis(expiryMillis);
                        }
                        db.pantryDao().updatePantryItem(existing);
                        savedBillItems.add(item);
                        updated++;
                    }
                } else {
                    PantryItemEntity entity = new PantryItemEntity(item.name, item.quantity, expiryMillis);
                    entity.setAvailable(true);
                    long rowId = db.pantryDao().insertPantryItem(entity);
                    entity.setId((int) rowId);
                    insertedEntities.add(entity);
                    savedBillItems.add(item);
                    existingPantry.add(entity);
                    existingMap.put(key, entity);
                }
            }

            final String ym = new SimpleDateFormat("yyyy-MM", Locale.ROOT).format(new Date());
            if (logSpend && meta.grandTotal > 0.0) {
                CookingCraftAndPantryUtil.addMonthlySpend(activity.getApplicationContext(), ym, meta.grandTotal);
            }
            if (!savedBillItems.isEmpty()) {
                ReceiptAdvancedParserUtil.saveScanHistoryEntry(activity.getApplicationContext(),
                        new ReceiptAdvancedParserUtil.ScanHistoryEntry(
                                new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date()),
                                meta.storeName.isEmpty() ? "Receipt" : meta.storeName,
                                savedBillItems.size(),
                                meta.grandTotal));
            }

            List<GroceryItemEntity> matchingGroceries =
                    ReceiptAdvancedParserUtil.findMatchingUnpurchasedGroceryItems(
                            db.groceryDao().getAllGroceryItemsList(), savedBillItems);

            final int finalAdded = insertedEntities.size();
            final int finalUpdated = updated;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                View anchor = activity.findViewById(android.R.id.content);
                if (finalUpdated > 0) {
                    Toast.makeText(activity,
                            activity.getString(R.string.receipt_scan_updated_existing_toast, finalAdded, finalUpdated),
                            Toast.LENGTH_SHORT).show();
                } else if (anchor != null && finalAdded > 0) {
                    Snackbar.make(anchor,
                                    activity.getString(R.string.receipt_pro_undo_msg, finalAdded),
                                    Snackbar.LENGTH_LONG)
                            .setAction(R.string.receipt_pro_undo_btn, v -> diskExecutor.execute(() -> {
                                for (PantryItemEntity ent : insertedEntities) {
                                    db.pantryDao().deletePantryItem(ent);
                                }
                                if (logSpend && meta.grandTotal > 0.0) {
                                    CookingCraftAndPantryUtil.addMonthlySpend(
                                            activity.getApplicationContext(), ym, -meta.grandTotal);
                                }
                                activity.runOnUiThread(actions::onPantryUpdated);
                            }))
                            .show();
                } else {
                    Toast.makeText(activity,
                            activity.getResources().getQuantityString(
                                    R.plurals.bill_import_added_plurals, finalAdded, finalAdded),
                            Toast.LENGTH_SHORT).show();
                }

                // #27 Offer checking off matching Grocery List items
                if (!matchingGroceries.isEmpty()) {
                    new MaterialAlertDialogBuilder(activity)
                            .setTitle(R.string.receipt_pro_match_grocery_title)
                            .setMessage(activity.getString(
                                    R.string.receipt_pro_match_grocery_msg, matchingGroceries.size()))
                            .setPositiveButton(android.R.string.ok, (d1, w) -> diskExecutor.execute(() -> {
                                for (GroceryItemEntity g : matchingGroceries) {
                                    db.groceryDao().updatePurchasedStatus(g.getId(), true);
                                }
                            }))
                            .setNegativeButton(R.string.action_cancel, null)
                            .show();
                }
                actions.onPantryUpdated();
            });
        });
    }

    private static void showHistoryDialog(Context context) {
        List<ReceiptAdvancedParserUtil.ScanHistoryEntry> list =
                ReceiptAdvancedParserUtil.loadScanHistory(context);
        String msg;
        if (list.isEmpty()) {
            msg = context.getString(R.string.receipt_pro_history_empty);
        } else {
            StringBuilder sb = new StringBuilder();
            for (ReceiptAdvancedParserUtil.ScanHistoryEntry e : list) {
                sb.append(String.format(Locale.ROOT, "* %s · %s (%d items, ₹%.0f)\n",
                        e.dateLabel, e.storeName, e.itemCount, e.grandTotal));
            }
            msg = sb.toString().trim();
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.receipt_pro_history)
                .setMessage(msg)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private static void showCategoryShelfLifeDialog(Context context) {
        String[] cats = new String[] {"Dairy", "Produce", "Protein", "Grains", "Spices", "Snacks", "Beverages"};
        Map<String, Integer> overrides = ReceiptAdvancedParserUtil.loadAllCategoryShelfLifeDays(context);
        CharSequence[] items = new CharSequence[cats.length];
        for (int i = 0; i < cats.length; i++) {
            Integer val = overrides.get(cats[i]);
            items[i] = cats[i] + " (" + (val != null ? val + "d" : "default") + ")";
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.receipt_pro_shelf_life)
                .setItems(items, (d1, idx) -> {
                    EditText input = new EditText(context);
                    input.setInputType(InputType.TYPE_CLASS_NUMBER);
                    input.setHint(R.string.receipt_scan_hint_expiry_days);
                    new MaterialAlertDialogBuilder(context)
                            .setTitle(cats[idx])
                            .setView(input)
                            .setPositiveButton(android.R.string.ok, (d2, w) -> {
                                try {
                                    int days = Integer.parseInt(input.getText().toString().trim());
                                    ReceiptAdvancedParserUtil.saveCategoryShelfLifeDays(context, cats[idx], days);
                                } catch (Exception ignored) {
                                }
                            })
                            .setNegativeButton(R.string.action_cancel, null)
                            .show();
                })
                .setNegativeButton(android.R.string.ok, null)
                .show();
    }

    @Nullable
    private static Bitmap loadThumbFromPath(@Nullable String path) {
        if (path == null || path.isEmpty()) return null;
        try {
            return BitmapFactory.decodeFile(path);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static MaterialButton makeOutlinedButton(Context context, int textRes) {
        float d = context.getResources().getDisplayMetrics().density;
        MaterialButton btn = new MaterialButton(
                context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btn.setText(textRes);
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setMinHeight((int) (48 * d));
        btn.setPadding((int) (6 * d), (int) (4 * d), (int) (6 * d), (int) (4 * d));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp.setMarginEnd((int) (4 * d));
        btn.setLayoutParams(lp);
        return btn;
    }

    private static MaterialButton makeCompactButton(Context context, int textRes) {
        float d = context.getResources().getDisplayMetrics().density;
        MaterialButton btn = new MaterialButton(
                context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btn.setText(textRes);
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setMinHeight((int) (40 * d));
        btn.setPadding((int) (8 * d), 0, (int) (8 * d), 0);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart((int) (3 * d));
        btn.setLayoutParams(lp);
        return btn;
    }

    private static String readClipboardText(Context context) {
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null || !cm.hasPrimaryClip()) return "";
        ClipData clip = cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) return "";
        CharSequence cs = clip.getItemAt(0).coerceToText(context);
        return cs != null ? cs.toString().trim() : "";
    }
}
