// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RectF;
import android.net.Uri;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class CancellationIntentStateFlowTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    // Item 36: intent type, scheme and size validation.

    @Test
    public void validator_requiresExactMimeTypes() {
        assertTrue(SharedIntentValidator.isAddRecipeShareMime("text/plain"));
        assertTrue(SharedIntentValidator.isAddRecipeShareMime("Text/HTML; charset=utf-8"));
        assertTrue(SharedIntentValidator.isAddRecipeShareMime("application/octet-stream"));
        assertFalse(SharedIntentValidator.isAddRecipeShareMime("text/html-evil"));
        assertFalse(SharedIntentValidator.isAddRecipeShareMime("text/plainx"));
        assertFalse(SharedIntentValidator.isAddRecipeShareMime("image/png"));
        assertFalse(SharedIntentValidator.isAddRecipeShareMime(null));
        assertFalse(SharedIntentValidator.isAddRecipeShareMime("not a mime"));

        assertTrue(SharedIntentValidator.isGroceryShareMime("image/jpeg"));
        assertTrue(SharedIntentValidator.isGroceryShareMime("application/pdf"));
        assertFalse(SharedIntentValidator.isGroceryShareMime("image/*"));
        assertFalse(SharedIntentValidator.isGroceryShareMime("application/pdfx"));
        assertFalse(SharedIntentValidator.isGroceryShareMime("text/plain"));
        assertTrue(SharedIntentValidator.isPdfMime("application/pdf"));
        assertFalse(SharedIntentValidator.isPdfMime("application/x-pdf"));
    }

    @Test
    public void validator_schemeSizeTextAndRecipeIdRules() {
        assertTrue(SharedIntentValidator.isAllowedStreamScheme("content"));
        assertFalse(SharedIntentValidator.isAllowedStreamScheme("file"));
        assertFalse(SharedIntentValidator.isAllowedStreamScheme("http"));
        assertFalse(SharedIntentValidator.isAllowedStreamScheme(null));

        assertTrue(SharedIntentValidator.isSharedStreamSizeWithinLimit(-1L));
        assertTrue(SharedIntentValidator.isSharedStreamSizeWithinLimit(1024L));
        assertFalse(SharedIntentValidator.isSharedStreamSizeWithinLimit(0L));
        assertFalse(SharedIntentValidator.isSharedStreamSizeWithinLimit(
                SharedIntentValidator.MAX_SHARED_STREAM_BYTES + 1L));

        assertTrue(SharedIntentValidator.isSharedTextWithinLimit(null));
        assertTrue(SharedIntentValidator.isSharedTextWithinLimit("recipe"));
        char[] huge = new char[SharedIntentValidator.MAX_SHARED_TEXT_CHARS + 1];
        assertFalse(SharedIntentValidator.isSharedTextWithinLimit(new String(huge)));

        assertFalse(SharedIntentValidator.shouldHonorRecipeIdExtra(
                "android.intent.action.SEND"));
        assertFalse(SharedIntentValidator.shouldHonorRecipeIdExtra(
                "android.intent.action.SEND_MULTIPLE"));
        assertTrue(SharedIntentValidator.shouldHonorRecipeIdExtra(null));
        assertTrue(SharedIntentValidator.shouldHonorRecipeIdExtra(
                "android.intent.action.MAIN"));
    }

    // Item 9: Java cancellation with Future and token, late guards.

    @Test
    public void ocrImport_cancelledTokenDropsResult() {
        AtomicBoolean cancelled = new AtomicBoolean(true);
        assertNull(OcrImportHelper.toParsedRecipe("Soup\nIngredients\nWater", cancelled));
        assertNull(OcrImportHelper.toBillItems("Milk 33", cancelled));
        assertNull(OcrImportHelper.parseReceiptOrPayload("Milk 33", cancelled));
        assertNotNull(OcrImportHelper.parseReceiptOrPayload(
                "Milk 33", new AtomicBoolean(false)));
    }

    @Test
    public void ocrImport_futureCancelFlipsTokenAndDropsQueuedWork() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        CountDownLatch release = new CountDownLatch(1);
        try {
            executor.submit(() -> {
                release.await(5, TimeUnit.SECONDS);
                return null;
            });
            AtomicBoolean token = new AtomicBoolean(false);
            Future<OcrImportHelper.ReceiptImportResult> future =
                    OcrImportHelper.submitParseReceiptOrPayload(executor, "Milk 33", token);
            assertTrue(future.cancel(true));
            assertTrue(token.get());
            release.countDown();
            try {
                assertNull(future.get(5, TimeUnit.SECONDS));
            } catch (CancellationException expected) {
                // Queued work cancelled before it started.
            }
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    public void receiptOcr_cancelledScanDeliversNoLateCallback() {
        AtomicBoolean token = new AtomicBoolean(true);
        ReceiptPhotoOcrHelper.ScanOptions options = new ReceiptPhotoOcrHelper.ScanOptions(
                0, ReceiptImageProcessorUtil.ContrastPreset.MEDIUM, false, null, token);
        AtomicBoolean called = new AtomicBoolean(false);
        ReceiptPhotoOcrHelper.Callback callback = new ReceiptPhotoOcrHelper.Callback() {
            @Override
            public void onTextRecognized(String rawText) {
                called.set(true);
            }

            @Override
            public void onError(Exception error) {
                called.set(true);
            }
        };
        Future<?> future = ReceiptPhotoOcrHelper.recognizeTextFromUri(
                RuntimeEnvironment.getApplication(),
                Uri.parse("content://example/receipt.jpg"),
                options, Runnable::run, callback);
        assertNotNull(future);
        assertFalse(called.get());
    }

    @Test
    public void backupZip_cancelledWriteAndReadRollBack() throws Exception {
        File sourcePhotosDir = tempFolder.newFolder("src_photos");
        RecipeEntity recipe = new RecipeEntity("Dal", "Mom", "Main Course", "");
        BackupHelper.BackupBundle bundle = new BackupHelper.BackupBundle();
        bundle.recipes.add(recipe);

        ByteArrayOutputStream cancelledOut = new ByteArrayOutputStream();
        assertFalse(BackupHelper.writeBackupZipToStream(
                cancelledOut, bundle, sourcePhotosDir, null, new AtomicBoolean(true)));
        assertEquals(0, cancelledOut.size());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(BackupHelper.writeBackupZipToStream(out, bundle, sourcePhotosDir, null));

        File destPhotosDir = tempFolder.newFolder("dst_photos");
        AtomicBoolean token = new AtomicBoolean(false);
        InputStream cancellingStream = new FilterInputStream(
                new ByteArrayInputStream(out.toByteArray())) {
            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                int read = super.read(buffer, offset, length);
                token.set(true);
                return read;
            }
        };
        BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                cancellingStream, destPhotosDir, null, token);
        assertTrue(restored.recipes.isEmpty());
        File[] leftovers = destPhotosDir.listFiles();
        assertTrue(leftovers == null || leftovers.length == 0);
    }

    // Item 8: StateFlow bridges are cached, not rebuilt per call.

    @Test
    public void stateFlowBridges_returnSameInstance() {
        Application app = RuntimeEnvironment.getApplication();
        GroceryListViewModel grocery = new GroceryListViewModel(app);
        assertSame(grocery.getGroceryStateFlow(), grocery.getGroceryStateFlow());
        assertSame(grocery.getPantryStateFlow(), grocery.getPantryStateFlow());
        assertSame(grocery.getAllGroceryItems(), grocery.getAllGroceryItems());

        MealPlannerViewModel planner = new MealPlannerViewModel(app);
        assertSame(planner.getMealPlanStateFlow(), planner.getMealPlanStateFlow());

        RecipeViewModel recipes = new RecipeViewModel(app);
        assertSame(recipes.getAllRecipesStateFlow(), recipes.getAllRecipesStateFlow());
        assertSame(recipes.getUniqueChefsStateFlow(), recipes.getUniqueChefsStateFlow());
        assertSame(recipes.getAllLabelsStateFlow(), recipes.getAllLabelsStateFlow());

        AddRecipeViewModel addRecipe = new AddRecipeViewModel(app);
        assertSame(addRecipe.getImportingStateFlow(), addRecipe.getImportingStateFlow());
        assertSame(addRecipe.getImportOutcomeStateFlow(), addRecipe.getImportOutcomeStateFlow());
        assertEquals(Boolean.FALSE, addRecipe.getImportingStateFlow().getValue());
        assertNull(addRecipe.getImportOutcomeStateFlow().getValue());

        RecipeDetailViewModel detail = new RecipeDetailViewModel(app);
        assertSame(detail.getCurrentServingsStateFlow(), detail.getCurrentServingsStateFlow());
        assertEquals(Integer.valueOf(2), detail.getCurrentServingsStateFlow().getValue());
    }

    // Item 12: recycle without a pool, alias safe.

    @Test
    public void receiptBitmaps_recycleOnceAndAliasSafe() {
        Bitmap bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(Color.WHITE);
        ReceiptImageProcessorUtil.safeRecycle(bmp);
        assertTrue(bmp.isRecycled());
        ReceiptImageProcessorUtil.safeRecycle(bmp);
        ReceiptImageProcessorUtil.safeRecycle(null);

        List<Bitmap> pages = new ArrayList<>();
        pages.add(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888));
        pages.add(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888));
        List<Bitmap> copy = new ArrayList<>(pages);
        ReceiptImageProcessorUtil.recycleAll(pages);
        assertTrue(pages.isEmpty());
        for (Bitmap page : copy) {
            assertTrue(page.isRecycled());
        }

        Bitmap tiny = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
        tiny.eraseColor(Color.GRAY);
        assertSame(tiny, ReceiptImageProcessorUtil.rotateDegrees(tiny, 0));
        Bitmap twoPx = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        assertSame(twoPx, ReceiptImageProcessorUtil.cropNormalized(
                twoPx, new RectF(0f, 0f, 1f, 1f)));
        ReceiptImageProcessorUtil.safeRecycle(twoPx);
        Bitmap lifted = ReceiptImageProcessorUtil.removeShadows(tiny);
        assertNotNull(lifted);
        assertFalse("source must not be recycled through an alias", tiny.isRecycled());
        ReceiptImageProcessorUtil.safeRecycle(lifted);
        ReceiptImageProcessorUtil.safeRecycle(tiny);
        if (lifted == tiny) {
            fail("removeShadows must return a new bitmap");
        }
    }
}
