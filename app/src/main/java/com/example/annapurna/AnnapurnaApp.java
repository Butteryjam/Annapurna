// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;

import androidx.annotation.NonNull;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class AnnapurnaApp extends Application {
    private static final String TAG = "AnnapurnaApp";
    public static final String CHANNEL_ID_TIMER = "annapurna_cooking_timer";
    public static final int CHANNEL_NAME_TIMER = R.string.notification_channel_timer_name;

    public static final String CHANNEL_ID_PANTRY_EXPIRY = "annapurna_pantry_expiry";
    public static final int CHANNEL_NAME_PANTRY_EXPIRY =
            R.string.notification_channel_pantry_expiry_name;

    public static final String ACTION_SHORTCUT_ADD_RECIPE = "com.example.annapurna.action.ADD_RECIPE";
    public static final String ACTION_SHORTCUT_GROCERY = "com.example.annapurna.action.GROCERY_LIST";

    private final ExecutorService diskIOExecutor = Executors.newFixedThreadPool(2);
    private final AtomicBoolean isDrainingQueue = new AtomicBoolean(false);

    @Override
    public void onCreate() {
        super.onCreate();
        LanguageHelper.applySavedLanguage(this);
        ThemeHelper.applySavedAppearance(this);
        diskIOExecutor.execute(this::publishAppShortcuts);
        diskIOExecutor.execute(() -> PantryExpiryNotifier.schedulePeriodicCheck(this));
        diskIOExecutor.execute(() -> PantryExpiryNotifier.checkAndNotify(this));
        diskIOExecutor.execute(() -> MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(this));
        registerQueueReconnectSync();
    }

    public ExecutorService getDiskIOExecutor() {
        return diskIOExecutor;
    }

    /** Drains ready offline-queued recipe links automatically when connectivity returns. */
    private void registerQueueReconnectSync() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) return;
            cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(@NonNull Network network) {
                    drainOfflineQueueIfReady();
                }
            });
        } catch (Exception e) {
            AppLog.warn(TAG, "Network callback unavailable", e);
        }
    }

    /** Outcome summary for one sequential offline queue drain pass. */
    public static final class QueueBatchResult {
        public final int imported;
        public final int skippedDuplicates;
        public final int failed;

        public QueueBatchResult(int imported, int skippedDuplicates, int failed) {
            this.imported = imported;
            this.skippedDuplicates = skippedDuplicates;
            this.failed = failed;
        }
    }

    /** Drains ready offline queued links on a background thread and returns counts. */
    public QueueBatchResult drainOfflineQueueNow() {
        if (!isDrainingQueue.compareAndSet(false, true)) {
            return new QueueBatchResult(0, 0, 0);
        }
        int imported = 0;
        int skippedDuplicates = 0;
        int failed = 0;
        try {
            if (!ImportQueueStore.isOnline(this)) {
                return new QueueBatchResult(0, 0, 0);
            }
            List<ImportQueueStore.QueuedItem> items = ImportQueueStore.queuedItems(this);
            if (items.isEmpty()) {
                return new QueueBatchResult(0, 0, 0);
            }
            long now = System.currentTimeMillis();
            AppDatabase db = AppDatabase.getInstance(this);
            for (ImportQueueStore.QueuedItem item : items) {
                if (item.nextRetryAfterMillis > now) continue;
                if (item.retryCount >= ImportQueueStore.MAX_AUTO_RETRIES) continue;
                String cleanUrl = LinkParserUtil.normalizeWebUrl(item.url);
                if (cleanUrl.isEmpty()) {
                    ImportQueueStore.remove(this, item.url);
                    continue;
                }
                // A retry started from the screen owns this link until it is saved or fails.
                if (!ImportQueueStore.beginRetry(item.url)) continue;
                try {
                    String source = LinkParserUtil.detectSource(cleanUrl);
                    WebRecipeParserUtil.ParsedWebRecipe parsed =
                            AddRecipeImportHelper.fetchAndParseRecipe(
                                    this, cleanUrl, source,
                                    ThemeHelper.isTranslateImportsEnabled(this),
                                    getString(R.string.import_original_text_header),
                                    LanguageHelper.effectiveAppLanguageCode(this),
                                    null);
                    if (parsed != null && !parsed.needsManualEntry && !parsed.name.isEmpty()) {
                        boolean duplicateExists = false;
                        if (!LinkParserUtil.duplicateImportKey(parsed.sourceUrl).isEmpty()) {
                            for (RecipeEntity existing : db.recipeDao().getAllRecipesList()) {
                                if (LinkParserUtil.isSameImportUrl(parsed.sourceUrl, existing.getVideoPath())) {
                                    duplicateExists = true;
                                    break;
                                }
                            }
                        }
                        if (duplicateExists) {
                            ImportQueueStore.remove(this, item.url);
                            skippedDuplicates++;
                            continue;
                        }
                        String thumbUrl = parsed.thumbnailUrl;
                        if (RemoteThumbnailSaver.isRemoteThumbnail(thumbUrl)) {
                            String saved = RemoteThumbnailSaver.saveThumbnailLocally(this, thumbUrl);
                            if (saved != null) thumbUrl = saved;
                        }
                        RecipeEntity entity = new RecipeEntity(
                                parsed.name,
                                parsed.chef.isEmpty() ? getString(R.string.app_name) : parsed.chef,
                                parsed.category.isEmpty() ? "General" : parsed.category,
                                parsed.sourceUrl
                        );
                        entity.setIngredients(parsed.ingredients);
                        entity.setInstructions(parsed.instructions);
                        entity.setCookingNotes(parsed.notes);
                        entity.setCalories(parsed.calories);
                        entity.setProtein(parsed.protein);
                        entity.setCarbs(parsed.carbs);
                        entity.setFats(parsed.fats);
                        entity.setFiber(parsed.fiber);
                        entity.setSugar(parsed.sugar);
                        entity.setSodium(parsed.sodium);
                        entity.setSaturatedFat(parsed.saturatedFat);
                        entity.setServingWeightGrams(parsed.servingWeightGrams);
                        entity.setNutritionSource(parsed.nutritionSource);
                        entity.setSourceLanguage(parsed.sourceLanguage);
                        entity.setOriginalName(parsed.originalName);
                        entity.setOriginalIngredients(parsed.originalIngredients);
                        entity.setOriginalInstructions(parsed.originalInstructions);
                        entity.setCookware(parsed.cookware);
                        entity.setDietaryTags(parsed.dietaryTags);
                        entity.setYieldText(parsed.yieldText);
                        entity.setIntroSkipSeconds(parsed.introSkipSeconds);
                        entity.setVideoSource(LinkParserUtil.detectSource(parsed.sourceUrl));
                        entity.setThumbnailUrl(thumbUrl);
                        entity.setUpdatedAtMillis(System.currentTimeMillis());
                        long newId = db.recipeDao().insertRecipe(entity);
                        if (newId > 0) {
                            ImportHistoryStore.record(this, new ImportHistoryStore.Entry(
                                    (int) newId, entity.getName(), entity.getVideoPath(),
                                    entity.getVideoSource(), System.currentTimeMillis()));
                        }
                        ImportQueueStore.remove(this, item.url);
                        imported++;
                    } else {
                        ImportQueueStore.recordFailure(this, item.url, "incomplete_or_blocked",
                                parsed != null ? parsed.retryAfterMs : 0L);
                        failed++;
                    }
                } catch (Exception e) {
                    ImportQueueStore.recordFailure(this, item.url, "network_error", 0L);
                    failed++;
                } finally {
                    ImportQueueStore.endRetry(item.url);
                }
            }
        } finally {
            isDrainingQueue.set(false);
        }
        return new QueueBatchResult(imported, skippedDuplicates, failed);
    }

    public void drainOfflineQueueIfReady() {
        diskIOExecutor.execute(this::drainOfflineQueueNow);
    }

    private void publishAppShortcuts() {
        Intent addRecipeIntent = new Intent(this, MainActivity.class)
                .setAction(ACTION_SHORTCUT_ADD_RECIPE);
        ShortcutInfoCompat addRecipeShortcut = new ShortcutInfoCompat.Builder(this, "add_recipe")
                .setShortLabel(getString(R.string.shortcut_add_recipe_short))
                .setLongLabel(getString(R.string.shortcut_add_recipe_long))
                .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_add))
                .setIntent(addRecipeIntent)
                .build();

        Intent groceryIntent = new Intent(this, MainActivity.class)
                .setAction(ACTION_SHORTCUT_GROCERY);
        ShortcutInfoCompat groceryShortcut = new ShortcutInfoCompat.Builder(this, "grocery_list")
                .setShortLabel(getString(R.string.shortcut_grocery_short))
                .setLongLabel(getString(R.string.shortcut_grocery_long))
                .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_grocery))
                .setIntent(groceryIntent)
                .build();

        ShortcutManagerCompat.setDynamicShortcuts(this, Arrays.asList(addRecipeShortcut, groceryShortcut));
    }
}
