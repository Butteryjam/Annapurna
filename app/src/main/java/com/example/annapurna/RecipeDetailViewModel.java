// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.List;

public class RecipeDetailViewModel extends AndroidViewModel {

    private final RecipeRepository repository;
    private final MutableLiveData<Integer> currentServings = new MutableLiveData<>(2);
    private kotlinx.coroutines.flow.StateFlow<Integer> currentServingsStateFlow;

    public RecipeDetailViewModel(@NonNull Application application) {
        super(application);
        repository = new RecipeRepository(application);
    }

    public LiveData<RecipeEntity> getRecipeById(int recipeId) {
        return repository.getRecipeById(recipeId);
    }

    public LiveData<List<RecipeLabelEntity>> getLabelsForRecipe(int recipeId) {
        return repository.getLabelsForRecipe(recipeId);
    }

    public LiveData<Integer> getCurrentServings() {
        return currentServings;
    }

    /** Cached StateFlow bridge; same instance on every call. */
    public synchronized kotlinx.coroutines.flow.StateFlow<Integer> getCurrentServingsStateFlow() {
        if (currentServingsStateFlow == null) {
            currentServingsStateFlow = ViewModelCoroutinesExtensionsKt.toStateFlow(
                    currentServings, this, 2);
        }
        return currentServingsStateFlow;
    }

    public void setCurrentServings(int servings) {
        if (servings > 0) {
            currentServings.setValue(servings);
        }
    }

    public void toggleFavorite(int recipeId, boolean currentFavoriteStatus) {
        repository.updateFavoriteStatus(recipeId, !currentFavoriteStatus);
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
}
