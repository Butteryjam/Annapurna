// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bridges raw OCR text copied, scanned, or shared from screenshots, paper
 * supermarket bills, or QR payloads directly into
 * {@link WebRecipeParserUtil.ParsedWebRecipe} or
 * {@link BillTextParserUtil.ParsedBillItem} lists.
 */
public final class OcrImportHelper {

    public static final class ReceiptImportResult {
        public final ReceiptOcrEnhancerUtil.PayloadClassification payload;
        public final ReceiptOcrEnhancerUtil.ReceiptMeta meta;
        public final List<BillTextParserUtil.ParsedBillItem> items;
        public final boolean weakQuality;

        public ReceiptImportResult(
                ReceiptOcrEnhancerUtil.PayloadClassification payload,
                ReceiptOcrEnhancerUtil.ReceiptMeta meta,
                List<BillTextParserUtil.ParsedBillItem> items,
                boolean weakQuality) {
            this.payload = payload;
            this.meta = meta;
            this.items = items;
            this.weakQuality = weakQuality;
        }
    }

    private OcrImportHelper() {
    }

    public static WebRecipeParserUtil.ParsedWebRecipe toParsedRecipe(String rawOcrText) {
        return toParsedRecipe(rawOcrText, null);
    }

    /**
     * Token aware variant. Returns null when cancelled before or between
     * parse stages, so a late result is never applied after the caller
     * navigated away. A null token means never cancelled.
     */
    public static WebRecipeParserUtil.ParsedWebRecipe toParsedRecipe(
            String rawOcrText, AtomicBoolean cancelled) {
        if (isCancelled(cancelled)) return null;
        OcrTextExtractorUtil.ParsedOcrRecipe ocr = OcrTextExtractorUtil.parseScannedText(rawOcrText);
        if (isCancelled(cancelled)) return null;
        WebRecipeParserUtil.ParsedWebRecipe parsed = new WebRecipeParserUtil.ParsedWebRecipe();
        parsed.name = ocr.getTitle();
        parsed.ingredients = ocr.getJoinedIngredients();
        parsed.instructions = ocr.getJoinedInstructions();
        parsed.hasRichDetails = !parsed.ingredients.isEmpty() || !parsed.instructions.isEmpty();

        if (isCancelled(cancelled)) return null;
        VideoSignalExtractor.MacroSignals macros =
                VideoSignalExtractor.extractMacrosFromText(rawOcrText, 2, "ocr_screenshot");
        if (macros.hasAnyMacro()) {
            parsed.calories = macros.calories;
            parsed.protein = macros.protein;
            parsed.carbs = macros.carbs;
            parsed.fats = macros.fats;
            parsed.fiber = macros.fiber;
            parsed.sodium = macros.sodium;
            parsed.nutritionSource = "ocr_screenshot";
        }
        return parsed;
    }

    public static List<BillTextParserUtil.ParsedBillItem> toBillItems(String rawOcrBillText) {
        return toBillItems(rawOcrBillText, null);
    }

    /** Token aware variant; returns null when cancelled. */
    public static List<BillTextParserUtil.ParsedBillItem> toBillItems(
            String rawOcrBillText, AtomicBoolean cancelled) {
        if (isCancelled(cancelled)) return null;
        List<BillTextParserUtil.ParsedBillItem> items =
                BillTextParserUtil.parseBillText(rawOcrBillText);
        return isCancelled(cancelled) ? null : items;
    }

    public static ReceiptImportResult parseReceiptOrPayload(String rawInput) {
        return parseReceiptOrPayload(rawInput, null);
    }

    /** Token aware variant; returns null when cancelled between stages. */
    public static ReceiptImportResult parseReceiptOrPayload(
            String rawInput, AtomicBoolean cancelled) {
        if (isCancelled(cancelled)) return null;
        ReceiptOcrEnhancerUtil.PayloadClassification cls =
                ReceiptOcrEnhancerUtil.classifyPayload(rawInput);
        if (isCancelled(cancelled)) return null;
        ReceiptOcrEnhancerUtil.ReceiptMeta meta =
                ReceiptOcrEnhancerUtil.extractReceiptMeta(rawInput);
        if (isCancelled(cancelled)) return null;
        List<BillTextParserUtil.ParsedBillItem> items =
                BillTextParserUtil.parseBillText(rawInput);
        if (isCancelled(cancelled)) return null;
        boolean weak = cls.type == ReceiptOcrEnhancerUtil.PayloadType.BILL_TEXT
                && ReceiptOcrEnhancerUtil.isWeakOcrText(rawInput, items.size());
        return new ReceiptImportResult(cls, meta, items, weak);
    }

    /**
     * Submits receipt parsing and returns its Future so the caller can
     * cancel queued work. Cancelling the Future also sets the token, so
     * work that already started stops at the next stage check and its
     * late result is dropped instead of delivered.
     */
    public static Future<ReceiptImportResult> submitParseReceiptOrPayload(
            ExecutorService executor, String rawInput, AtomicBoolean cancelled) {
        AtomicBoolean token = cancelled != null ? cancelled : new AtomicBoolean(false);
        return new CancellableFuture<>(executor.submit(
                () -> parseReceiptOrPayload(rawInput, token)), token);
    }

    public static Future<WebRecipeParserUtil.ParsedWebRecipe> submitToParsedRecipe(
            ExecutorService executor, String rawOcrText, AtomicBoolean cancelled) {
        AtomicBoolean token = cancelled != null ? cancelled : new AtomicBoolean(false);
        return new CancellableFuture<>(executor.submit(
                () -> toParsedRecipe(rawOcrText, token)), token);
    }

    static boolean isCancelled(AtomicBoolean cancelled) {
        return cancelled != null && cancelled.get();
    }
}
