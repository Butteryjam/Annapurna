// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import java.util.List;
import java.util.Set;

public class RecipeViewModel extends AndroidViewModel {

    private final RecipeRepository repository;
    private final LiveData<List<RecipeEntity>> allRecipes;
    private LiveData<List<String>> uniqueChefs;
    private LiveData<List<RecipeLabelEntity>> allLabels;
    private LiveData<List<RecipeLabelCrossRef>> allLabelCrossRefs;
    private kotlinx.coroutines.flow.StateFlow<List<RecipeEntity>> allRecipesStateFlow;
    private kotlinx.coroutines.flow.StateFlow<List<String>> uniqueChefsStateFlow;
    private kotlinx.coroutines.flow.StateFlow<List<RecipeLabelEntity>> allLabelsStateFlow;

    public RecipeViewModel(@NonNull Application application) {
        super(application);
        repository = new RecipeRepository(application);
        allRecipes = repository.getAllRecipes();
    }

    public LiveData<List<RecipeEntity>> getAllRecipes() {
        return allRecipes;
    }

    public LiveData<RecipeEntity> getRecipeById(int id) {
        return repository.getRecipeById(id);
    }

    public synchronized LiveData<List<String>> getUniqueChefs() {
        if (uniqueChefs == null) {
            uniqueChefs = repository.getUniqueChefs();
        }
        return uniqueChefs;
    }

    /** Cached StateFlow bridges; same instance on every call. */
    public synchronized kotlinx.coroutines.flow.StateFlow<List<RecipeEntity>> getAllRecipesStateFlow() {
        if (allRecipesStateFlow == null) {
            allRecipesStateFlow = ViewModelCoroutinesExtensionsKt.toStateFlow(
                    allRecipes, this, java.util.Collections.emptyList());
        }
        return allRecipesStateFlow;
    }

    public synchronized kotlinx.coroutines.flow.StateFlow<List<String>> getUniqueChefsStateFlow() {
        if (uniqueChefsStateFlow == null) {
            uniqueChefsStateFlow = ViewModelCoroutinesExtensionsKt.toStateFlow(
                    getUniqueChefs(), this, java.util.Collections.emptyList());
        }
        return uniqueChefsStateFlow;
    }

    public synchronized kotlinx.coroutines.flow.StateFlow<List<RecipeLabelEntity>> getAllLabelsStateFlow() {
        if (allLabelsStateFlow == null) {
            allLabelsStateFlow = ViewModelCoroutinesExtensionsKt.toStateFlow(
                    getAllLabels(), this, java.util.Collections.emptyList());
        }
        return allLabelsStateFlow;
    }

    public void findDuplicateRecipeByImportUrl(String url, int excludeRecipeId,
                                               RecipeRepository.DuplicateRecipeCallback callback) {
        repository.findDuplicateRecipeByImportUrl(url, excludeRecipeId, callback);
    }

    public synchronized LiveData<List<RecipeLabelEntity>> getAllLabels() {
        if (allLabels == null) {
            allLabels = repository.getAllLabels();
        }
        return allLabels;
    }

    public synchronized LiveData<List<RecipeLabelCrossRef>> getAllLabelCrossRefs() {
        if (allLabelCrossRefs == null) {
            allLabelCrossRefs = repository.getAllLabelCrossRefs();
        }
        return allLabelCrossRefs;
    }
    public LiveData<List<RecipeLabelEntity>> getLabelsForRecipe(int recipeId) {
        return repository.getLabelsForRecipe(recipeId);
    }
    public void addToCollection(Set<Integer> recipeIds, int labelId, String newName,
                                RecipeRepository.CollectionCallback callback) {
        repository.addToCollection(recipeIds, labelId, newName, callback);
    }

    public void createLabel(String name) { repository.createLabel(name); }
    public void renameLabel(int labelId, String name) { repository.renameLabel(labelId, name); }
    public void addRecipesToLabel(int labelId, List<Integer> recipeIds) {repository.addRecipesToLabel(labelId, recipeIds);}
    public void deleteLabel(int labelId) { repository.deleteLabel(labelId); }
    public void insertWithLabels(RecipeEntity recipe, List<String> labelNames) {
        repository.insertWithLabels(recipe, labelNames);
    }
    public void updateWithLabels(RecipeEntity recipe, List<String> labelNames) {
        repository.updateWithLabels(recipe, labelNames);
    }

    public void insert(RecipeEntity recipe) {
        repository.insert(recipe);
    }

    public void updateRecipe(RecipeEntity recipe) {
        repository.update(recipe);
    }

    public void deleteRecipe(RecipeEntity recipe) {
        repository.delete(recipe);
    }

    public void deleteRecipeWithSnapshot(
            RecipeEntity recipe,
            RecipeRepository.DeletionCallback callback
    ) {
        repository.deleteWithSnapshot(recipe, callback);
    }

    public void restoreDeletedRecipe(RecipeDeletionSnapshot snapshot) {
        repository.restoreDeletedRecipe(snapshot);
    }

    public void cleanupOrphanedMedia() {
        repository.cleanupOrphanedMedia();
    }

    /**
     * The stored value is flipped atomically in SQL, so the snapshot a caller
     * passes in is never written back over a newer state.
     */
    public void toggleFavorite(int recipeId, boolean currentFavoriteStatus) {
        repository.toggleFavoriteStatus(recipeId, null);
    }

    /** Same atomic toggle, with a main thread callback once the write settles. */
    public void toggleFavorite(int recipeId, Runnable onComplete) {
        repository.toggleFavoriteStatus(recipeId, onComplete);
    }
}
