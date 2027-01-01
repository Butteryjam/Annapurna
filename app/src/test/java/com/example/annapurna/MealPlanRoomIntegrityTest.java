// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.database.sqlite.SQLiteConstraintException;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class MealPlanRoomIntegrityTest {
    private AppDatabase db;
    private static final String WEEK = "2026-12-28";
    private static final String OTHER_WEEK = "2026-12-21";

    @Before
    public void setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase.class)
                .allowMainThreadQueries().build();
    }

    @After
    public void tearDown() {
        db.close();
    }

    private RecipeEntity recipe(String name, String chef) {
        RecipeEntity recipe = new RecipeEntity(name, chef, "Dinner", "");
        recipe.setId((int) db.recipeDao().insertRecipe(recipe));
        return recipe;
    }

    @Test
    public void cascadeDeletesOnlyPlansForDeletedRecipeAndRejectsOrphans() {
        RecipeEntity dal = recipe("Dal", "Mom");
        RecipeEntity rice = recipe("Rice", "Dad");
        db.mealPlanDao().insertMealPlans(Arrays.asList(
                new MealPlanEntity(WEEK, "Monday", "Dinner", dal.getId(), dal.getName()),
                new MealPlanEntity(WEEK, "Monday", "Lunch", rice.getId(), rice.getName())));
        assertEquals(2, db.mealPlanDao().getMealPlansForDay(WEEK, "Monday").size());
        db.recipeDao().deleteRecipe(dal);
        assertEquals(1, db.mealPlanDao().getMealPlansForDay(WEEK, "Monday").size());
        assertEquals(rice.getId(), db.mealPlanDao().getMealPlansForDay(WEEK, "Monday").get(0).getRecipeId());
        MealPlanEntity stale = new MealPlanEntity(WEEK, "Tuesday", "Lunch", dal.getId(), dal.getName());
        assertFalse(db.mealPlanDao().insertIfRecipeExists(stale));
        db.mealPlanDao().restoreExistingMealPlans(Collections.singletonList(stale));
        assertTrue(db.mealPlanDao().getMealPlansForDay(WEEK, "Tuesday").isEmpty());
        try {
            db.mealPlanDao().insertOrUpdateMealPlan(stale);
            fail("Foreign key must reject a direct orphan insert");
        } catch (SQLiteConstraintException expected) {
            // Direct inserts remain subject to the database constraint.
        }
    }

    @Test
    public void shiftWeekSkipsDeletedRecipeAndKeepsOtherWeeks() {
        RecipeEntity dal = recipe("Dal", "Mom");
        RecipeEntity rice = recipe("Rice", "Dad");
        MealPlanDao dao = db.mealPlanDao();
        dao.insertMealPlans(Arrays.asList(
                new MealPlanEntity(WEEK, "Monday", "Dinner", dal.getId(), "Dal"),
                new MealPlanEntity(WEEK, "Tuesday", "Lunch", rice.getId(), "Rice"),
                new MealPlanEntity(OTHER_WEEK, "Monday", "Dinner", rice.getId(), "Rice")));
        List<MealPlanEntity> shifted = HouseholdPlannerAndAutomationUtil.shiftMealPlanDays(
                dao.getMealPlansForWeek(WEEK), 1);
        db.recipeDao().deleteRecipe(dal);
        dao.replaceWeekWithExistingPlans(WEEK, shifted);
        assertEquals(1, dao.getMealPlansForWeek(WEEK).size());
        assertEquals(rice.getId(), dao.getMealPlan(WEEK, "Wednesday", "Lunch").getRecipeId());
        assertNull(dao.getMealPlan(WEEK, "Tuesday", "Dinner"));
        assertEquals(1, dao.getMealPlansForWeek(OTHER_WEEK).size());
        assertEquals(rice.getId(), dao.getMealPlan(OTHER_WEEK, "Monday", "Dinner").getRecipeId());
    }

    @Test
    public void replacingExistingRecipeUpdatesWithoutCascadingChildRows() {
        RecipeEntity dal = recipe("Dal", "Mom");
        db.mealPlanDao().insertOrUpdateMealPlan(
                new MealPlanEntity(WEEK, "Monday", "Dinner", dal.getId(), dal.getName()));
        dal.setChef("Dad");
        assertEquals(dal.getId(), db.recipeDao().insertRecipe(dal));
        assertEquals("Dad", db.recipeDao().getRecipeByIdDirect(dal.getId()).getChef());
        assertEquals(1, db.mealPlanDao().getMealPlansByRecipeId(dal.getId()).size());
    }

    @Test
    public void filteredQueriesPreserveDuplicateAndExpirySemantics() {
        GroceryItemEntity purchased = new GroceryItemEntity("Rice", "Manual");
        purchased.setPurchased(true);
        db.groceryDao().insertGroceryItems(Arrays.asList(purchased,
                new GroceryItemEntity("  Épinards  ", "Manual"),
                new GroceryItemEntity(null, "Manual")));
        assertTrue(db.groceryDao().hasUnpurchasedName("épinards"));
        assertFalse(db.groceryDao().hasUnpurchasedName("Rice"));
        assertEquals(1, db.groceryDao().getPurchasedItems().size());
        assertEquals(2, db.groceryDao().getUnpurchasedItems().size());
        assertEquals(Collections.singletonList("  Épinards  "), db.groceryDao().getUnpurchasedNames());

        PantryItemEntity unavailable = new PantryItemEntity("  Épinards  ", "1", 99L);
        unavailable.setAvailable(false);
        db.pantryDao().insertPantryItems(Arrays.asList(unavailable,
                new PantryItemEntity("Today", "2", 100L),
                new PantryItemEntity("No date", "3")));
        assertTrue(db.pantryDao().hasName("épinards"));
        assertEquals(3, db.pantryDao().getIds().size());
        assertEquals(1, db.pantryDao().getExpiredItems(100L).size());
        assertEquals("  Épinards  ", db.pantryDao().getExpiredItems(100L).get(0).getName());
    }

    @Test
    public void projectedDayNamesExcludeNullsWithoutChangingOtherRows() {
        RecipeEntity dal = recipe("Dal", "Mom");
        db.mealPlanDao().insertMealPlans(Arrays.asList(
                new MealPlanEntity(WEEK, "Monday", "Dinner", dal.getId(), "Dal"),
                new MealPlanEntity(WEEK, "Monday", "Lunch", dal.getId(), null),
                new MealPlanEntity(WEEK, null, "Dinner", dal.getId(), "Dal"),
                new MealPlanEntity(OTHER_WEEK, "Monday", "Dinner", dal.getId(), "Dal")));
        List<MealPlanDao.DayRecipeName> projected = db.mealPlanDao().getPlannedDayNames(WEEK);
        assertEquals(1, projected.size());
        assertEquals("Monday", projected.get(0).dayOfWeek);
        assertEquals("Dal", projected.get(0).recipeName);
        assertEquals(4, db.mealPlanDao().getAllMealPlansList().size());
    }

    @Test
    public void newBackupUsesSourceIdsNotLocalIdsAndDoesNotRestoreOrphans() throws Exception {
        RecipeEntity existing = recipe("Dal", "Mom");
        RecipeEntity unrelated = recipe("Rice", "Dad");
        RecipeEntity duplicateName = recipe("Dal", "Brother");
        BackupHelper.BackupBundle backup = new BackupHelper.BackupBundle();
        RecipeEntity source = new RecipeEntity("Dal", "Mom", "Dinner", "");
        source.setId(unrelated.getId()); // Same number in this backup belongs to a different recipe.
        backup.recipes.add(source);
        backup.mealPlans.add(new MealPlanEntity(WEEK, "Monday", "Dinner", source.getId(), "Dal"));
        backup.mealPlans.add(new MealPlanEntity(WEEK, "Tuesday", "Dinner", 999, "Dal"));
        backup.mealPlans.add(new MealPlanEntity(OTHER_WEEK, "Monday", "Dinner", source.getId(), "Dal"));
        BackupHelper.BackupBundle restored = BackupHelper.parseBackupBundleFromJsonString(
                BackupHelper.serializeBackupBundleToJsonString(backup));
        assertEquals(0, restored.recipes.get(0).getId());
        assertEquals("Mom", restored.recipesBySourceId.get(source.getId()).getChef());
        List<RecipeDao.RecipeIdentity> identities = db.recipeDao().getRecipeIdentities();
        assertTrue(BackupHelper.deduplicateByIdentity(identities, restored.recipes).isEmpty());
        Map<String, Integer> ids = new HashMap<>();
        for (RecipeDao.RecipeIdentity identity : identities) {
            ids.put(BackupHelper.recipeDedupKeyForRestore(identity), identity.id);
        }
        BackupHelper.restoreMealPlans(db, restored, identities, Collections.emptyList(), ids);
        assertEquals(existing.getId(), db.mealPlanDao().getMealPlan(WEEK, "Monday", "Dinner").getRecipeId());
        assertEquals(existing.getId(), db.mealPlanDao().getMealPlan(OTHER_WEEK, "Monday", "Dinner").getRecipeId());
        assertNull(db.mealPlanDao().getMealPlan(WEEK, "Tuesday", "Dinner"));
        assertTrue(db.mealPlanDao().getMealPlansByRecipeId(unrelated.getId()).isEmpty());
        assertTrue(db.mealPlanDao().getMealPlansByRecipeId(duplicateName.getId()).isEmpty());
    }

    @Test
    public void legacyBackupUsesOnlyUnambiguousNamesAndKeepsOccupiedSlots() {
        RecipeEntity dal = recipe("Dal", "Mom");
        recipe("Dal", "Dad");
        RecipeEntity rice = recipe("Rice", "Mom");
        BackupHelper.BackupBundle backup = new BackupHelper.BackupBundle();
        backup.mealPlans.add(new MealPlanEntity(WEEK, "Monday", "Dinner", 999, "Rice"));
        backup.mealPlans.add(new MealPlanEntity(WEEK, "Tuesday", "Dinner", dal.getId(), "Dal"));
        backup.mealPlans.add(new MealPlanEntity(WEEK, "Wednesday", "Dinner", rice.getId(), "Missing"));
        backup.mealPlans.add(new MealPlanEntity(WEEK, "Thursday", "Dinner", 999, "Rice"));
        db.mealPlanDao().insertOrUpdateMealPlan(new MealPlanEntity(WEEK, "Thursday", "Dinner", dal.getId(), "Dal"));
        BackupHelper.restoreMealPlans(db, backup, db.recipeDao().getRecipeIdentities(),
                Collections.emptyList(), Collections.emptyMap());
        assertEquals(rice.getId(), db.mealPlanDao().getMealPlan(WEEK, "Monday", "Dinner").getRecipeId());
        assertNull(db.mealPlanDao().getMealPlan(WEEK, "Tuesday", "Dinner"));
        assertNull(db.mealPlanDao().getMealPlan(WEEK, "Wednesday", "Dinner"));
        assertEquals(dal.getId(), db.mealPlanDao().getMealPlan(WEEK, "Thursday", "Dinner").getRecipeId());
    }
}
