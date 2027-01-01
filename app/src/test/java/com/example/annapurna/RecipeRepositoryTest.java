// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import androidx.room.Room;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class RecipeRepositoryTest {
    private AppDatabase db;
    private int sourceId;

    @Before
    public void setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase.class)
                .allowMainThreadQueries().build();
        sourceId = (int) db.recipeDao().insertRecipe(new RecipeEntity("Dal", "Chef", "Dinner", ""));
    }

    @After
    public void tearDown() {
        db.close();
    }

    private int addLabel(String name) {
        return (int) db.recipeLabelDao().insertLabel(new RecipeLabelEntity(name));
    }

    private int duplicateSource() {
        RecipeEntity source = db.recipeDao().getAllRecipesList().get(0);
        return (int) RecipeRepository.insertDuplicate(
                db, RecipeDetailHelper.duplicateOf(source, "Dal (Copy)"), sourceId);
    }

    @Test
    public void insertDuplicate_copiesSameLabelsAndKeepsOriginalOnes() {
        int family = addLabel("Family");
        int quick = addLabel("Quick");
        db.recipeLabelDao().insertCrossRefs(Arrays.asList(
                new RecipeLabelCrossRef(sourceId, family), new RecipeLabelCrossRef(sourceId, quick)));

        int copyId = duplicateSource();

        for (int id : new int[]{sourceId, copyId}) {
            List<RecipeLabelEntity> labels = db.recipeLabelDao().getLabelsForRecipeList(id);
            assertEquals(2, labels.size());
            assertEquals(family, labels.get(0).getId());
            assertEquals(quick, labels.get(1).getId());
        }
    }

    @Test
    public void insertDuplicate_withoutLabelsAddsNone() {
        int copyId = duplicateSource();

        assertEquals(2, db.recipeDao().getAllRecipesList().size());
        assertTrue(db.recipeLabelDao().getCrossRefsForRecipe(copyId).isEmpty());
    }

    @Test
    public void insertDuplicate_deletedSourceReturnsMinusOneAndAddsNoRow() {
        RecipeEntity source = db.recipeDao().getRecipeByIdDirect(sourceId);
        db.recipeDao().deleteRecipe(source);

        long copyId = RecipeRepository.insertDuplicate(
                db, RecipeDetailHelper.duplicateOf(source, "Dal (Copy)"), sourceId);

        assertEquals(-1L, copyId);
        assertTrue(db.recipeDao().getAllRecipesList().isEmpty());
    }

    @Test
    public void toggleFavoriteStatus_twiceReturnsToOriginalValue() {
        assertFalse(db.recipeDao().getRecipeByIdDirect(sourceId).isFavorite());

        assertEquals(1, db.recipeDao().toggleFavoriteStatus(sourceId));
        assertTrue(db.recipeDao().getRecipeByIdDirect(sourceId).isFavorite());

        assertEquals(1, db.recipeDao().toggleFavoriteStatus(sourceId));
        assertFalse(db.recipeDao().getRecipeByIdDirect(sourceId).isFavorite());

        assertEquals(0, db.recipeDao().toggleFavoriteStatus(sourceId + 1000));
    }

    @Test
    public void insertGroceryItemIfAbsent_secondAddLeavesOneRow() {
        assertTrue(db.groceryDao().insertGroceryItemIfAbsent(
                new GroceryItemEntity("Rice", "Manual")));
        assertFalse(db.groceryDao().insertGroceryItemIfAbsent(
                new GroceryItemEntity("rice", "Manual")));

        assertEquals(1, db.groceryDao().getAllGroceryItemsList().size());
    }

    @Test
    public void insertPantryItemIfAbsent_secondAddLeavesOneRow() {
        assertTrue(db.pantryDao().insertPantryItemIfAbsent(
                new PantryItemEntity("Rice", "1 kg")));
        assertFalse(db.pantryDao().insertPantryItemIfAbsent(
                new PantryItemEntity("RICE", "2 kg")));

        assertEquals(1, db.pantryDao().getAllPantryItemsList().size());
    }

    @Test
    public void insertSelectedIngredientsToGrocery_deletedRecipeAddsNothing() {
        GroceryRepository.AddResult plan =
                RecipeRepository.insertSelectedIngredientsToGrocery(
                        db, sourceId + 1000, Collections.singletonList("Rice"), "Dal");

        assertNull(plan);
        assertTrue(db.groceryDao().getAllGroceryItemsList().isEmpty());
    }

    @Test
    public void insertSelectedIngredientsToGrocery_repeatSkipsDuplicates() {
        GroceryRepository.AddResult first =
                RecipeRepository.insertSelectedIngredientsToGrocery(
                        db, sourceId, Arrays.asList("Rice", "rice"), "Dal");
        GroceryRepository.AddResult second =
                RecipeRepository.insertSelectedIngredientsToGrocery(
                        db, sourceId, Collections.singletonList("Rice"), "Dal");

        assertEquals(1, first.changedCount());
        assertEquals(1, first.duplicateCount);
        assertEquals(0, second.changedCount());
        assertEquals(1, second.duplicateCount);
        assertEquals(1, db.groceryDao().getAllGroceryItemsList().size());
    }

    @Test
    public void updateWithLabels_deletedRecipeWritesNothing() {
        RecipeEntity ghost = new RecipeEntity("Dal", "Chef", "Dinner", "");
        ghost.setId(sourceId + 1000);

        boolean updated = RecipeRepository.updateWithLabelsIfExists(
                db, ghost, Collections.singletonList("Family"));

        assertFalse(updated);
        assertTrue(db.recipeLabelDao().getCrossRefsForRecipe(ghost.getId()).isEmpty());
        assertEquals(1, db.recipeDao().getAllRecipesList().size());
    }

    @Test
    public void updateWithLabels_existingRecipeUpdatesAndLabels() {
        RecipeEntity recipe = db.recipeDao().getAllRecipesList().get(0);
        recipe.setName("Dal Fry");

        boolean updated = RecipeRepository.updateWithLabelsIfExists(
                db, recipe, Collections.singletonList("Family"));

        assertTrue(updated);
        assertEquals("Dal Fry", db.recipeDao().getAllRecipesList().get(0).getName());
        assertEquals(1, db.recipeLabelDao().getLabelsForRecipeList(sourceId).size());
    }
}
