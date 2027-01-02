// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Intent;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import com.google.android.material.chip.Chip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

@RunWith(RobolectricTestRunner.class)
@Config(application = AnnapurnaApp.class, sdk = 35)
public class PortionPresetChipsTest {

    private static final int HALF = 0;
    private static final int ONE = 1;
    private static final int DOUBLE = 2;
    private static final int TRIPLE = 3;
    private static final int NONE = -1;

    private AnnapurnaApp app;
    private AppDatabase db;

    @Before
    public void setUp() {
        app = (AnnapurnaApp) RuntimeEnvironment.getApplication();
        db = AppDatabase.getInstance(app);
    }

    @After
    public void cleanUp() throws Exception {
        app.getDiskIOExecutor().submit(db::clearAllTables).get(5, TimeUnit.SECONDS);
    }

    private ActivityController<RecipeDetailActivity> screenFor(int servings) throws Exception {
        RecipeEntity dal = new RecipeEntity("Dal", "Dadi", "Dinner", "");
        dal.setServings(servings);
        dal.setIngredients("4 cups dal");
        int id = app.getDiskIOExecutor().submit(() -> {
            db.clearAllTables();
            return (int) db.recipeDao().insertRecipe(dal);
        }).get(5, TimeUnit.SECONDS);
        return Robolectric.buildActivity(RecipeDetailActivity.class,
                new Intent(app, RecipeDetailActivity.class)
                        .putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, id));
    }

    private static RecipeDetailActivity awaitRecipe(RecipeDetailActivity activity) throws Exception {
        TextView title = activity.findViewById(R.id.txtDetailTitle);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            ShadowLooper.idleMainLooper();
            if ("Dal".contentEquals(title.getText())) return activity;
            Thread.sleep(20);
        }
        fail("The recipe did not load");
        return activity;
    }

    private static Chip chip(RecipeDetailActivity activity, int index) {
        ViewGroup group = activity.findViewById(R.id.chipGroupPortions);
        return (Chip) group.getChildAt(index);
    }

    private static void assertScreen(
            RecipeDetailActivity activity, int servings, String ingredient, int selectedChip) {
        assertEquals(activity.getResources().getQuantityString(
                        R.plurals.servings_count_plurals, servings, servings),
                ((TextView) activity.findViewById(R.id.txtServingCount)).getText().toString());
        ViewGroup ingredients = activity.findViewById(R.id.layoutIngredientsContainer);
        assertEquals(ingredient, ((CheckBox) ingredients.getChildAt(0)).getText().toString());
        for (int i = HALF; i <= TRIPLE; i++) {
            assertEquals("Chip " + i, i == selectedChip, chip(activity, i).isChecked());
        }
    }

    @Test
    public void chipsChangeServingsAndIngredientsTogether() throws Exception {
        try (ActivityController<RecipeDetailActivity> screen = screenFor(4)) {
            RecipeDetailActivity activity = awaitRecipe(screen.setup().get());
            assertScreen(activity, 4, "4 cups dal", ONE);

            chip(activity, DOUBLE).performClick();
            assertScreen(activity, 8, "8 cups dal", DOUBLE);
            // A second tap on the same chip changes nothing.
            chip(activity, DOUBLE).performClick();
            assertScreen(activity, 8, "8 cups dal", DOUBLE);

            activity.findViewById(R.id.btnIncreaseServings).performClick();
            assertScreen(activity, 9, "9 cups dal", NONE);

            chip(activity, HALF).performClick();
            assertScreen(activity, 2, "2 cups dal", HALF);
            chip(activity, ONE).performClick();
            assertScreen(activity, 4, "4 cups dal", ONE);
        }
    }

    @Test
    public void selectedChipSurvivesRotation() throws Exception {
        try (ActivityController<RecipeDetailActivity> screen = screenFor(4)) {
            chip(awaitRecipe(screen.setup().get()), TRIPLE).performClick();
            assertScreen(awaitRecipe(screen.recreate().get()), 12, "12 cups dal", TRIPLE);
        }
    }

    @Test
    public void threeTimesTwentyStopsAtFifty() throws Exception {
        try (ActivityController<RecipeDetailActivity> screen = screenFor(20)) {
            RecipeDetailActivity activity = awaitRecipe(screen.setup().get());
            chip(activity, TRIPLE).performClick();
            assertScreen(activity, 50, "10 cups dal", TRIPLE);
        }
    }
}
