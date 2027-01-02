// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.LiveData;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class RecipeRepository {

    public interface DeletionCallback {
        void onDeleted(RecipeDeletionSnapshot snapshot);
    }

    public interface DuplicateRecipeCallback {
        void onResult(RecipeEntity duplicate);
    }

    private final Context appContext;
    private final AppDatabase db;
    private final RecipeDao recipeDao;
    private final MealPlanDao mealPlanDao;
    private final RecipeLabelDao labelDao;
    private final LiveData<List<RecipeEntity>> allRecipes;
    private final ExecutorService executorService;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public RecipeRepository(Application application) {
        this.appContext = application.getApplicationContext();
        db = AppDatabase.getInstance(application);
        recipeDao = db.recipeDao();
        mealPlanDao = db.mealPlanDao();
        labelDao = db.recipeLabelDao();
        allRecipes = recipeDao.getAllRecipes();
        executorService = application instanceof AnnapurnaApp
                ? ((AnnapurnaApp) application).getDiskIOExecutor()
                : Executors.newSingleThreadExecutor();
    }

    public LiveData<List<RecipeEntity>> getAllRecipes() {
        return allRecipes;
    }

    public LiveData<RecipeEntity> getRecipeById(int id) {
        return recipeDao.getRecipeById(id);
    }

    public LiveData<List<String>> getUniqueChefs() {
        return recipeDao.getUniqueChefs();
    }

    /**
     * Finds a saved recipe imported from the same link, comparing canonical
     * forms so older stored variants (youtu.be, tracking parameters, and so
     * on) still match. The recipe being edited is excluded by id. The result
     * is delivered on the main thread, or null when there is no duplicate.
     */
    public void findDuplicateRecipeByImportUrl(String url, int excludeRecipeId,
                                               DuplicateRecipeCallback callback) {
        if (callback == null) return;
        if (LinkParserUtil.duplicateImportKey(url).isEmpty()) {
            mainHandler.post(() -> callback.onResult(null));
            return;
        }
        executorService.execute(() -> {
            RecipeEntity duplicate = null;
            for (RecipeEntity recipe : recipeDao.getAllRecipesList()) {
                if (recipe.getId() != excludeRecipeId
                        && LinkParserUtil.isSameImportUrl(url, recipe.getVideoPath())) {
                    duplicate = recipe;
                    break;
                }
            }
            RecipeEntity result = duplicate;
            mainHandler.post(() -> callback.onResult(result));
        });
    }

    public LiveData<List<RecipeLabelEntity>> getAllLabels() { return labelDao.getAllLabels(); }
    public LiveData<List<RecipeLabelCrossRef>> getAllLabelCrossRefs() { return labelDao.getAllCrossRefs(); }
    public LiveData<List<RecipeLabelEntity>> getLabelsForRecipe(int recipeId) {
        return labelDao.getLabelsForRecipe(recipeId);
    }

    /** Creates (or reuses) a label by name. Blank names are ignored. */
    public void createLabel(String rawName) {
        String name = RecipeLabelUtil.normalizeName(rawName);
        if (name.isEmpty()) return;
        executorService.execute(() -> labelDao.ensureLabelId(name));
    }

    public interface CollectionCallback {
        void onComplete(int added, int skipped);
        void onError();
    }

    /** A collection is a vault label. Add memberships without replacing other labels. */
    public void addToCollection(Set<Integer> recipeIds, int labelId, String newName,
                                CollectionCallback callback) {
        Set<Integer> ids = new HashSet<>(recipeIds);
        executorService.execute(() -> {
            try {
                int added = labelDao.addToCollection(ids, labelId, newName);
                mainHandler.post(() -> callback.onComplete(added, ids.size() - added));
            } catch (RuntimeException error) {
                AppLog.warn("RecipeRepository", "Could not add recipes to collection", error);
                mainHandler.post(callback::onError);
            }
        });
    }

    /** Renames a label; renaming onto an existing label merges assignments into it. */
    public void renameLabel(int labelId, String rawName) {
        String name = RecipeLabelUtil.normalizeName(rawName);
        if (labelId <= 0 || name.isEmpty()) return;
        executorService.execute(() -> db.runInTransaction(() -> {
            RecipeLabelEntity existing = labelDao.getLabelByName(name);
            if (existing != null && existing.getId() != labelId) {
                labelDao.moveCrossRefs(labelId, existing.getId());
                labelDao.deleteLabelById(labelId);
            } else {
                RecipeLabelEntity label = new RecipeLabelEntity(name);
                label.setId(labelId);
                labelDao.updateLabel(label);
            }
        }));
    }
    /** Assigns existing recipes to a label, keeping their other labels. */
    public void addRecipesToLabel(int labelId, List<Integer> recipeIds) {
        if (labelId <= 0 || recipeIds.isEmpty()) return;
        List<RecipeLabelCrossRef> refs = new ArrayList<>();
        for (int recipeId : recipeIds) {
            refs.add(new RecipeLabelCrossRef(recipeId, labelId));
        }
        executorService.execute(() -> labelDao.insertCrossRefs(refs));
    }

    /** Removes a label and its assignments; recipes themselves are kept. */
    public void deleteLabel(int labelId) {
        if (labelId <= 0) return;
        executorService.execute(() -> labelDao.deleteLabelById(labelId));
    }

    public void insertWithLabels(RecipeEntity recipe, List<String> labelNames) {
        executorService.execute(() -> db.runInTransaction(() -> {
            long id = recipeDao.insertRecipe(recipe);
            recipe.setId((int) id);
            replaceLabels(recipe.getId(), labelNames);
            if (ImportHistoryStore.isImportUrl(recipe.getVideoPath())) {
                ImportHistoryStore.record(appContext, new ImportHistoryStore.Entry(
                        recipe.getId(), recipe.getName(), recipe.getVideoPath(),
                        recipe.getVideoSource(), System.currentTimeMillis()));
            }
        }));
    }

    public void updateWithLabels(RecipeEntity recipe, List<String> labelNames) {
        executorService.execute(() -> {
            boolean updated = updateWithLabelsIfExists(db, recipe, labelNames);
            if (!updated) return;
            mealPlanDao.updateRecipeNameForMealPlans(recipe.getId(), recipe.getName());
            MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(appContext);
            TodayMealWidgetProvider.sendRefreshBroadcast(appContext);
        });
    }

    /**
     * Updates a recipe and its labels only when the row still exists, in one
     * transaction. Returns false without writing label cross refs when the
     * recipe was deleted after the edit form opened. Call off main thread.
     */
    static boolean updateWithLabelsIfExists(AppDatabase db, RecipeEntity recipe,
                                            List<String> labelNames) {
        return db.runInTransaction(() -> {
            if (!db.recipeDao().recipeExists(recipe.getId())) return false;
            db.recipeDao().updateRecipe(recipe);
            RecipeLabelDao labelDao = db.recipeLabelDao();
            labelDao.deleteCrossRefsForRecipe(recipe.getId());
            List<RecipeLabelCrossRef> refs = new ArrayList<>();
            for (String name : RecipeLabelUtil.normalizeNames(labelNames)) {
                RecipeLabelEntity existing = labelDao.getLabelByName(name);
                int labelId;
                if (existing != null) {
                    labelId = existing.getId();
                } else {
                    long inserted = labelDao.insertLabel(new RecipeLabelEntity(name));
                    if (inserted > 0) {
                        labelId = (int) inserted;
                    } else {
                        RecipeLabelEntity raced = labelDao.getLabelByName(name);
                        labelId = raced != null ? raced.getId() : -1;
                    }
                }
                if (labelId > 0) refs.add(new RecipeLabelCrossRef(recipe.getId(), labelId));
            }
            if (!refs.isEmpty()) labelDao.insertCrossRefs(refs);
            return true;
        });
    }

    /**
     * Inserts a duplicated recipe with the source's labels. Call off the main
     * thread. Returns minus one without inserting anything when the source
     * recipe no longer exists, so a stale detail screen cannot resurrect a
     * deleted recipe through Duplicate.
     */
    static long insertDuplicate(AppDatabase db, RecipeEntity copy, int sourceId) {
        return db.runInTransaction(() -> {
            if (!db.recipeDao().recipeExists(sourceId)) return -1L;
            long newId = db.recipeDao().insertRecipe(copy);
            db.recipeLabelDao().copyCrossRefs(sourceId, (int) newId);
            return newId;
        });
    }

    /**
     * Adds the selected ingredients to the grocery list for a recipe. The
     * existence check, the duplicate check and the insert share one
     * transaction. Returns null without inserting anything when the recipe
     * no longer exists. Call off the main thread.
     */
    static GroceryRepository.AddResult insertSelectedIngredientsToGrocery(
            AppDatabase db, int recipeId, List<String> selectedNames, String recipeName) {
        return db.runInTransaction(() -> {
            if (!db.recipeDao().recipeExists(recipeId)) return null;
            java.util.Set<String> existingKeys = RecipeDetailHelper.groceryNameKeys(
                    db.groceryDao().getUnpurchasedNames());
            RecipeDetailHelper.GroceryInsertPlan plan =
                    RecipeDetailHelper.planGroceryInsert(selectedNames, existingKeys, recipeName);
            if (!plan.itemsToAdd.isEmpty()) {
                db.groceryDao().insertGroceryItems(plan.itemsToAdd);
            }
            return new GroceryRepository.AddResult(plan.itemsToAdd.size(), 0, plan.skippedDuplicates);
        });
    }

    private int ensureLabelId(String name) {
        RecipeLabelEntity existing = labelDao.getLabelByName(name);
        if (existing != null) return existing.getId();
        long id = labelDao.insertLabel(new RecipeLabelEntity(name));
        if (id > 0) return (int) id;
        RecipeLabelEntity raced = labelDao.getLabelByName(name);
        return raced != null ? raced.getId() : -1;
    }

    private void replaceLabels(int recipeId, List<String> labelNames) {
        labelDao.deleteCrossRefsForRecipe(recipeId);
        List<RecipeLabelCrossRef> refs = new ArrayList<>();
        for (String name : RecipeLabelUtil.normalizeNames(labelNames)) {
            int labelId = labelDao.ensureLabelId(name);
            if (labelId > 0) refs.add(new RecipeLabelCrossRef(recipeId, labelId));
        }
        if (!refs.isEmpty()) labelDao.insertCrossRefs(refs);
    }

    public void insert(RecipeEntity recipe) {
        executorService.execute(() -> recipeDao.insertRecipe(recipe));
    }

    public void update(RecipeEntity recipe) {
        executorService.execute(() -> {
            if (!recipeDao.recipeExists(recipe.getId())) return;
            recipeDao.updateRecipe(recipe);
            mealPlanDao.updateRecipeNameForMealPlans(recipe.getId(), recipe.getName());
            MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(appContext);
            TodayMealWidgetProvider.sendRefreshBroadcast(appContext);
        });
    }

    public void delete(RecipeEntity recipe) {
        executorService.execute(() -> {
            mealPlanDao.deleteMealPlansByRecipeId(recipe.getId());
            recipeDao.deleteRecipe(recipe);
            MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(appContext);
            TodayMealWidgetProvider.sendRefreshBroadcast(appContext);
        });
    }

    public void deleteWithSnapshot(RecipeEntity recipe, DeletionCallback callback) {
        executorService.execute(() -> {
            RecipeDeletionSnapshot snapshot = RecipeDeletionSnapshot.captureAndDelete(db, recipe);
            TodayMealWidgetProvider.sendRefreshBroadcast(appContext);
            if (callback != null) {
                mainHandler.post(() -> callback.onDeleted(snapshot));
            }
        });
    }

    public void restoreDeletedRecipe(RecipeDeletionSnapshot snapshot) {
        executorService.execute(() -> {
            snapshot.restore(db);
            TodayMealWidgetProvider.sendRefreshBroadcast(appContext);
        });
    }

    /** Undo one import: delete the recipe it created and drop its history entry. */
    public void undoImport(int recipeId, Runnable onDone) {
        executorService.execute(() -> {
            mealPlanDao.deleteMealPlansByRecipeId(recipeId);
            recipeDao.deleteRecipesByIds(java.util.Collections.singletonList(recipeId));
            ImportHistoryStore.remove(appContext, recipeId);
            MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(appContext);
            TodayMealWidgetProvider.sendRefreshBroadcast(appContext);
            if (onDone != null) mainHandler.post(onDone);
        });
    }

    public void cleanupOrphanedMedia() {
        executorService.execute(() -> MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(appContext));
    }

    public void updateFavoriteStatus(int id, boolean isFavorite) {
        executorService.execute(() -> recipeDao.updateFavoriteStatus(id, isFavorite));
    }

    /**
     * Atomically flips the stored favourite value. The completion callback,
     * when given, runs on the main thread after the write finishes or fails,
     * so callers can release an in flight guard either way.
     */
    public void toggleFavoriteStatus(int id, Runnable onComplete) {
        executorService.execute(() -> {
            try {
                recipeDao.toggleFavoriteStatus(id);
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }
}
