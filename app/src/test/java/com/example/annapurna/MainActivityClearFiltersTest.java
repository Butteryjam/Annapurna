// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class MainActivityClearFiltersTest {

    private AppDatabase db;

    private static void runOffMainThread(Runnable work) throws InterruptedException {
        Thread thread = new Thread(work);
        thread.start();
        thread.join(5000);
    }

    private static void awaitCondition(BooleanSupplier condition, String failureMessage)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(25);
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(failureMessage, condition.getAsBoolean());
    }

    @Before
    public void setUp() throws InterruptedException {
        Application app = RuntimeEnvironment.getApplication();
        db = AppDatabase.getInstance(app);
        runOffMainThread(db::clearAllTables);
    }

    @After
    public void tearDown() throws InterruptedException {
        runOffMainThread(db::clearAllTables);
    }

    @Test
    public void bulkSelection_canCancelThenAddAndClearsAfterSuccess() throws InterruptedException {
        runOffMainThread(() -> {
            db.recipeDao().insertRecipe(new RecipeEntity("Dal", "", "", ""));
            db.recipeDao().insertRecipe(new RecipeEntity("Rice", "", "", ""));
        });
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity activity = controller.setup().get();
            RecyclerView list = activity.findViewById(R.id.rvRecipes);
            RecipeAdapter adapter = (RecipeAdapter) list.getAdapter();
            awaitCondition(() -> adapter.getItemCount() == 2, "Expected two recipes");
            RecipeAdapter.RecipeViewHolder card = adapter.onCreateViewHolder(list, 0);
            adapter.onBindViewHolder(card, 0);
            assertTrue(card.itemView.createAccessibilityNodeInfo().getActionList().stream()
                    .anyMatch(action -> action.getId() == AccessibilityNodeInfo.ACTION_LONG_CLICK
                            && activity.getString(R.string.action_select_recipes).equals(action.getLabel())));
            assertTrue(card.itemView.performAccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, null));
            adapter.onBindViewHolder(card, 1);
            assertTrue(card.itemView.performClick());
            adapter.onBindViewHolder(card, 1);
            assertTrue(card.itemView.isSelected());
            assertTrue(((CheckBox) card.itemView.findViewById(R.id.checkRecipeSelected)).isChecked());

            AlertDialog first = openCollectionDialog(activity);
            first.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            adapter.onBindViewHolder(card, 0);
            assertTrue(card.itemView.isSelected());
            assertTrue(((CheckBox) card.itemView.findViewById(R.id.checkRecipeSelected)).isChecked());

            AlertDialog picker = openCollectionDialog(activity);
            EditText name = picker.findViewById(R.id.etCollectionName);
            assertEquals(View.VISIBLE, name.getVisibility());
            picker.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            assertTrue(picker.isShowing());
            name.setText("Dinner");
            picker.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            awaitCondition(() -> !picker.isShowing(), "Expected bulk add to complete");

            adapter.onBindViewHolder(card, 0);
            assertFalse(card.itemView.isSelected());
            assertEquals(View.GONE, card.itemView.findViewById(R.id.checkRecipeSelected).getVisibility());
            assertEquals(View.VISIBLE, card.itemView.findViewById(R.id.btnItemFavorite).getVisibility());
            AtomicInteger count = new AtomicInteger();
            runOffMainThread(() -> count.set(db.recipeLabelDao().getAllCrossRefsList().size()));
            assertEquals(2, count.get());
        }
    }

    private static AlertDialog openCollectionDialog(MainActivity activity) {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        TextView action = activity.findViewById(R.id.actionAddToCollection);
        assertEquals(activity.getString(R.string.action_add_to_collection), action.getText().toString());
        assertTrue(action.performClick());
        return (AlertDialog) ShadowDialog.getLatestDialog();
    }

    @Test
    public void searchIntentAppliesOnLaunchAndWhenActivityReceivesNewIntent()
            throws InterruptedException {
        runOffMainThread(() -> db.recipeDao().insertRecipe(
                new RecipeEntity("Masala Dosa", "Mom", "Breakfast", "")));

        Intent launchIntent = new Intent(RuntimeEnvironment.getApplication(), MainActivity.class);
        launchIntent.putExtra(MainActivity.EXTRA_SEARCH_QUERY, "  masala  ");
        try (ActivityController<MainActivity> controller =
                     Robolectric.buildActivity(MainActivity.class, launchIntent)) {
            MainActivity activity = controller.setup().get();
            EditText search = activity.findViewById(R.id.etSearch);
            RecyclerView recipes = activity.findViewById(R.id.rvRecipes);

            assertEquals("masala", search.getText().toString());
            awaitCondition(() -> recipes.getAdapter() != null
                            && recipes.getAdapter().getItemCount() == 1,
                    "Expected the launch query to filter recipes");

            Intent nextIntent = new Intent(RuntimeEnvironment.getApplication(), MainActivity.class);
            nextIntent.putExtra(MainActivity.EXTRA_SEARCH_QUERY, "poha");
            activity.onNewIntent(nextIntent);

            assertEquals("poha", search.getText().toString());
            awaitCondition(() -> recipes.getAdapter().getItemCount() == 0,
                    "Expected the new intent query to update recipe results");
        }
    }

    @Test
    public void firstRunEmptyState_keepsAddButtonAndHidesClearFilters() throws InterruptedException {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity activity = controller.setup().get();
            View emptyState = activity.findViewById(R.id.layoutEmptyState);
            View btnAdd = activity.findViewById(R.id.fabAddRecipe);
            View btnClear = activity.findViewById(R.id.btnClearFilters);
            TextView title = activity.findViewById(R.id.txtEmptyTitle);

            awaitCondition(
                    () -> emptyState.getVisibility() == View.VISIBLE,
                    "Expected empty state to become visible on first run"
            );

            assertEquals(View.VISIBLE, btnAdd.getVisibility());
            assertEquals(View.GONE, btnClear.getVisibility());
            assertEquals(activity.getString(R.string.empty_recipes_title), title.getText().toString());
        }
    }

    @Test
    public void filteredEmptyState_showsClearActionAndRestoresAllFiltersInOneTap()
            throws InterruptedException {
        runOffMainThread(() -> {
            RecipeEntity dal = new RecipeEntity("Dal Tadka", "Dadi", "Main Course", "");
            db.recipeDao().insertRecipe(dal);
            db.recipeLabelDao().insertLabel(new RecipeLabelEntity("Festive"));
        });

        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity activity = controller.setup().get();
            RecyclerView rvRecipes = activity.findViewById(R.id.rvRecipes);
            View emptyState = activity.findViewById(R.id.layoutEmptyState);
            View btnAdd = activity.findViewById(R.id.fabAddRecipe);
            View btnClear = activity.findViewById(R.id.btnClearFilters);
            EditText etSearch = activity.findViewById(R.id.etSearch);
            ChipGroup chipGroupCategories = activity.findViewById(R.id.chipGroupCategories);
            TextView title = activity.findViewById(R.id.txtEmptyTitle);

            awaitCondition(
                    () -> rvRecipes.getAdapter() != null
                            && rvRecipes.getAdapter().getItemCount() == 1,
                    "Expected recipe to load"
            );

            // Apply search + category filters that match zero recipes.
            etSearch.setText("nonexistent");
            chipGroupCategories.check(R.id.chipBreakfast);
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            assertEquals(View.GONE, rvRecipes.getVisibility());
            assertEquals(View.VISIBLE, emptyState.getVisibility());
            assertEquals(View.VISIBLE, btnAdd.getVisibility());
            assertEquals(View.VISIBLE, btnClear.getVisibility());
            assertEquals(activity.getString(R.string.empty_filtered_title), title.getText().toString());
            assertEquals(activity.getString(R.string.action_reset),
                    ((TextView) btnClear).getText().toString());

            // One tap restores search, category filter, and full list.
            btnClear.performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            assertEquals("", etSearch.getText().toString());
            assertEquals(R.id.chipAll, chipGroupCategories.getCheckedChipId());
            assertEquals(View.VISIBLE, rvRecipes.getVisibility());
            assertEquals(View.GONE, emptyState.getVisibility());
            assertEquals(1, rvRecipes.getAdapter().getItemCount());
        }
    }

    @Test
    public void clearSearch_afterImeSearch_refocusesAndKeepsCategory() throws InterruptedException {
        runOffMainThread(() -> {
            db.recipeDao().insertRecipe(new RecipeEntity("Poha", "Dadi", "Breakfast", ""));
            db.recipeDao().insertRecipe(new RecipeEntity("Dal", "Dadi", "Main Course", ""));
        });

        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity activity = controller.setup().get();
            RecyclerView recipes = activity.findViewById(R.id.rvRecipes);
            EditText search = activity.findViewById(R.id.etSearch);
            View clear = activity.findViewById(R.id.btnClearSearch);
            ChipGroup categories = activity.findViewById(R.id.chipGroupCategories);
            awaitCondition(() -> recipes.getAdapter() != null && recipes.getAdapter().getItemCount() == 2,
                    "Expected both recipes to load");

            categories.check(R.id.chipBreakfast);
            search.requestFocus();
            search.setText("missing");
            search.onEditorAction(EditorInfo.IME_ACTION_SEARCH);
            assertEquals(View.VISIBLE, clear.getVisibility());
            assertEquals(View.GONE, recipes.getVisibility());

            clear.performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            assertTrue(search.hasFocus());
            assertEquals("", search.getText().toString());
            assertEquals(View.GONE, clear.getVisibility());
            assertEquals(R.id.chipBreakfast, categories.getCheckedChipId());
            assertEquals(View.VISIBLE, recipes.getVisibility());
            awaitCondition(() -> recipes.getAdapter().getItemCount() == 1,
                    "Only the breakfast recipe should return");
        }
    }
}