// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;

import java.util.List;

/**
 * Data Access Object for recipe operations in Room database.
 */
@Dao
public interface RecipeDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertNewRecipe(RecipeEntity recipe);

    // REPLACE deletes the old parent row before inserting, which would cascade
    // to its label assignments and meal plans even when the recipe is only edited.
    @Transaction
    default long insertRecipe(RecipeEntity recipe) {
        long insertedId = insertNewRecipe(recipe);
        if (insertedId != -1L) return insertedId;
        updateRecipe(recipe);
        return recipe.getId();
    }

    @Update
    void updateRecipe(RecipeEntity recipe);

    // Added Room @Delete method for single entity deletion
    @Delete
    void deleteRecipe(RecipeEntity recipe);

    @Query("SELECT * FROM recipes ORDER BY id DESC")
    LiveData<List<RecipeEntity>> getAllRecipes();

    @Query("SELECT * FROM recipes ORDER BY id DESC")
    List<RecipeEntity> getAllRecipesList();

    /** Only the identity is needed for duplicate checks during sample/backup import. */
    class RecipeIdentity {
        public int id;
        public String name;
        public String chef;
    }

    @Query("SELECT id, name, chef FROM recipes ORDER BY id DESC")
    List<RecipeIdentity> getRecipeIdentities();

    @Query("SELECT * FROM recipes WHERE name LIKE '%' || :query || '%' OR ingredients LIKE '%' || :query || '%' OR instructions LIKE '%' || :query || '%' ORDER BY id DESC")
    List<RecipeEntity> searchRecipesFts(String query);

    @Query("DELETE FROM recipes WHERE id IN (:recipeIds)")
    void deleteRecipesByIds(List<Integer> recipeIds);

    @Query("SELECT * FROM recipes WHERE id = :id LIMIT 1")
    LiveData<RecipeEntity> getRecipeById(int id);

    @Query("SELECT * FROM recipes WHERE id = :id LIMIT 1")
    RecipeEntity getRecipeByIdDirect(int id);

    @Query("SELECT EXISTS(SELECT 1 FROM recipes WHERE id = :id)")
    boolean recipeExists(int id);

    @Query("SELECT DISTINCT chef FROM recipes WHERE chef IS NOT NULL AND chef != '' ORDER BY chef ASC")
    LiveData<List<String>> getUniqueChefs();

    @Query("UPDATE recipes SET isFavorite = :isFavorite WHERE id = :id")
    void updateFavoriteStatus(int id, boolean isFavorite);

    /**
     * Flips the stored value in one statement, so a stale snapshot held by a
     * caller can never overwrite a newer favourite state. Returns the number
     * of rows updated, which is zero when the recipe no longer exists.
     */
    @Query("UPDATE recipes SET isFavorite = NOT isFavorite WHERE id = :id")
    int toggleFavoriteStatus(int id);

    @Query("SELECT COUNT(*) FROM recipes WHERE isFavorite = 1")
    int getFavoriteRecipesCount();

    /**
     * Searches recipes by name or chef with optional category filtering.
     * Uses 'name' to match the column in RecipeEntity.
     */
    @Query("SELECT * FROM recipes WHERE " +
            "(:query = '' OR name LIKE '%' || :query || '%' OR chef LIKE '%' || :query || '%') " +
            "AND (:category = 'All' OR category = :category) " +
            "ORDER BY id DESC")
    LiveData<List<RecipeEntity>> searchRecipes(String query, String category);
}