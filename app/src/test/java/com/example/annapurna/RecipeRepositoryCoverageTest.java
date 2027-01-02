// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.Future;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(RobolectricTestRunner.class)
@Config(application = TodayMealWidgetProviderTest.WidgetApp.class, sdk = 35)
public class RecipeRepositoryCoverageTest {
    private TodayMealWidgetProviderTest.WidgetApp app;
    private AppDatabase db;
    private RecipeRepository repository;

    @Before
    public void setUp() {
        app = (TodayMealWidgetProviderTest.WidgetApp) RuntimeEnvironment.getApplication();
        db = AppDatabase.getInstance(app);
        // Robolectric may reuse the on-disk Room database within this sandbox.
        // Each test must start with its own empty data set.
        app.disk.execute(db::clearAllTables);
        app.disk.runAll();
        repository = new RecipeRepository(app);
    }

    private <T> T read(Callable<T> query) throws Exception {
        Future<T> result = app.disk.submit(query);
        app.disk.runAll();
        return result.get();
    }

    private RecipeEntity insert(String name, String url, String... labels) {
        RecipeEntity recipe = new RecipeEntity(name, "Chef", "Dinner", url);
        repository.insertWithLabels(recipe, Arrays.asList(labels));
        app.disk.runAll();
        assertTrue(recipe.getId() > 0);
        return recipe;
    }

    @Test
    public void insertAndUpdateNormalizeLabelsAndPropagateMealPlanName() throws Exception {
        RecipeEntity recipe = insert("Rice", "", " Dinner ", "dinner", "");
        assertEquals(1, (int) read(() -> db.recipeLabelDao()
                .getLabelsForRecipeList(recipe.getId()).size()));
        read(() -> db.mealPlanDao().insertOrUpdateMealPlan(
                new MealPlanEntity("Monday", "Dinner", recipe.getId(), "Rice")));
        recipe.setName("Lemon rice");
        repository.updateWithLabels(recipe, Collections.singletonList("Quick"));
        app.disk.runAll();

        assertEquals("Lemon rice", read(() -> db.recipeDao().getRecipeByIdDirect(recipe.getId())).getName());
        assertEquals("Lemon rice", read(() -> db.mealPlanDao()
                .getMealPlansByRecipeId(recipe.getId())).get(0).getRecipeName());
        assertEquals("Quick", read(() -> db.recipeLabelDao()
                .getLabelsForRecipeList(recipe.getId())).get(0).getName());
        repository.updateFavoriteStatus(recipe.getId(), true);
        app.disk.runAll();
        assertTrue(read(() -> db.recipeDao().getRecipeByIdDirect(recipe.getId())).isFavorite());
    }

    @Test
    public void duplicateLinkMatchesCanonicalUrlButExcludesEditedRecipe() {
        RecipeEntity recipe = insert("Pasta", "https://youtu.be/aBcDeFgHiJk");
        AtomicReference<RecipeEntity> found = new AtomicReference<>();
        AtomicInteger callbacks = new AtomicInteger();
        RecipeRepository.DuplicateRecipeCallback callback = item -> {
            found.set(item);
            callbacks.incrementAndGet();
            assertEquals(Looper.getMainLooper(), Looper.myLooper());
        };

        repository.findDuplicateRecipeByImportUrl(
                "https://www.youtube.com/watch?v=aBcDeFgHiJk&feature=share", -1, callback);
        app.disk.runAll();
        shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(found.get());
        assertEquals(recipe.getId(), found.get().getId());

        repository.findDuplicateRecipeByImportUrl(
                "https://youtu.be/aBcDeFgHiJk", recipe.getId(), callback);
        app.disk.runAll();
        shadowOf(Looper.getMainLooper()).idle();
        assertNull(found.get());
        repository.findDuplicateRecipeByImportUrl("", -1, callback);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(3, callbacks.get());
    }

    @Test
    public void deleteSnapshotRestoresRecipeMealPlanAndLabel() throws Exception {
        RecipeEntity recipe = insert("Soup", "", "Family");
        read(() -> db.mealPlanDao().insertOrUpdateMealPlan(
                new MealPlanEntity("Tuesday", "Lunch", recipe.getId(), recipe.getName())));
        AtomicReference<RecipeDeletionSnapshot> deleted = new AtomicReference<>();
        repository.deleteWithSnapshot(recipe, deleted::set);
        app.disk.runAll();
        shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(deleted.get());
        assertNull(read(() -> db.recipeDao().getRecipeByIdDirect(recipe.getId())));
        assertTrue(read(() -> db.mealPlanDao().getMealPlansByRecipeId(recipe.getId())).isEmpty());
        assertTrue(read(() -> db.recipeLabelDao().getLabelsForRecipeList(recipe.getId())).isEmpty());

        repository.restoreDeletedRecipe(deleted.get());
        app.disk.runAll();
        assertEquals("Soup", read(() -> db.recipeDao().getRecipeByIdDirect(recipe.getId())).getName());
        assertFalse(read(() -> db.mealPlanDao().getMealPlansByRecipeId(recipe.getId())).isEmpty());
        assertEquals("Family", read(() -> db.recipeLabelDao()
                .getLabelsForRecipeList(recipe.getId())).get(0).getName());
    }

    @Test
    public void blankLabelDoesNotCreateRowAndRenamingMergesExistingLabels() throws Exception {
        RecipeEntity recipe = insert("Salad", "", "Lunch", "Fresh");
        int lunch = read(() -> db.recipeLabelDao().getLabelByName("Lunch")).getId();
        repository.createLabel("   ");
        repository.renameLabel(lunch, "Fresh");
        app.disk.runAll();

        assertNull(read(() -> db.recipeLabelDao().getLabelByName("Lunch")));
        assertEquals(1, (int) read(() -> db.recipeLabelDao().getAllLabelsList().size()));
        assertEquals("Fresh", read(() -> db.recipeLabelDao()
                .getLabelsForRecipeList(recipe.getId())).get(0).getName());
    }
}
