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
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class RecipeDeletionSnapshotTest {
    private AppDatabase db;
    private RecipeEntity recipe;

    @Before
    public void setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase.class)
                .allowMainThreadQueries().build();
        recipe = new RecipeEntity("Dal", "Chef", "Dinner", "");
        recipe.setId((int) db.recipeDao().insertRecipe(recipe));
    }

    @After
    public void tearDown() {
        db.close();
    }

    private int addLabel(String name) {
        return (int) db.recipeLabelDao().insertLabel(new RecipeLabelEntity(name));
    }

    @Test
    public void undoRestoresBothLabelsAndAllMealSlots() {
        int id = recipe.getId();
        int family = addLabel("Family");
        int quick = addLabel("Quick");
        db.recipeLabelDao().insertCrossRefs(Arrays.asList(
                new RecipeLabelCrossRef(id, family), new RecipeLabelCrossRef(id, quick)));
        db.mealPlanDao().insertMealPlans(Arrays.asList(
                new MealPlanEntity("Monday", "Lunch", id, recipe.getName()),
                new MealPlanEntity("Tuesday", "Dinner", id, recipe.getName())));

        RecipeDeletionSnapshot snapshot = RecipeDeletionSnapshot.captureAndDelete(db, recipe);
        assertTrue(db.recipeDao().getAllRecipesList().isEmpty());
        assertTrue(db.recipeLabelDao().getCrossRefsForRecipe(id).isEmpty());
        assertTrue(db.mealPlanDao().getMealPlansByRecipeId(id).isEmpty());

        snapshot.restore(db);

        assertEquals(id, db.recipeDao().getAllRecipesList().get(0).getId());
        List<RecipeLabelEntity> labels = db.recipeLabelDao().getLabelsForRecipeList(id);
        assertEquals(2, labels.size());
        assertEquals(family, labels.get(0).getId());
        assertEquals(quick, labels.get(1).getId());
        assertEquals(2, db.mealPlanDao().getMealPlansByRecipeId(id).size());
        assertEquals(id, db.mealPlanDao().getMealPlan(MealPlanWeekUtil.getCurrentWeekStartDate(), "Monday", "Lunch").getRecipeId());
        assertEquals(id, db.mealPlanDao().getMealPlan(MealPlanWeekUtil.getCurrentWeekStartDate(), "Tuesday", "Dinner").getRecipeId());
    }

    @Test
    public void undoSkipsRemovedLabelAndKeepsRemainingLabelWithoutMealPlans() {
        int id = recipe.getId();
        int kept = addLabel("Family");
        int removed = addLabel("Quick");
        db.recipeLabelDao().insertCrossRefs(Arrays.asList(
                new RecipeLabelCrossRef(id, kept), new RecipeLabelCrossRef(id, removed)));

        RecipeDeletionSnapshot snapshot = RecipeDeletionSnapshot.captureAndDelete(db, recipe);
        db.recipeLabelDao().deleteLabelById(removed);
        snapshot.restore(db);

        List<RecipeLabelCrossRef> refs = db.recipeLabelDao().getCrossRefsForRecipe(id);
        assertEquals(1, refs.size());
        assertEquals(kept, refs.get(0).getLabelId());
        assertTrue(db.mealPlanDao().getMealPlansByRecipeId(id).isEmpty());
    }

    @Test
    public void undoAfterTwoDeletionsRestoresOnlyTheMatchingRecipe() {
        RecipeEntity second = new RecipeEntity("Rice", "Chef", "Lunch", "");
        second.setId((int) db.recipeDao().insertRecipe(second));

        RecipeDeletionSnapshot.captureAndDelete(db, recipe);
        RecipeDeletionSnapshot latest = RecipeDeletionSnapshot.captureAndDelete(db, second);
        latest.restore(db);

        List<RecipeEntity> recipes = db.recipeDao().getAllRecipesList();
        assertEquals(1, recipes.size());
        assertEquals(second.getId(), recipes.get(0).getId());
    }
}
