// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.database.sqlite.SQLiteConstraintException;

import androidx.room.Room;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;

@RunWith(AndroidJUnit4.class)
public class AppDatabaseMigrationTest {

    private static final String TEST_DB = "migration-test-db";

    @Rule
    public MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            AppDatabase.class
    );

    @Test
    public void migrate5To6AddsServingsDefault2() throws IOException {
        try (SupportSQLiteDatabase db = helper.createDatabase(TEST_DB, 5)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, isFavorite, videoPlaybackPosition) " +
                    "VALUES ('Khichdi', 'Mom', 'Main Course', '', 10, 20, 0, 0)");
        }

        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(TEST_DB, 6, true, AppDatabase.MIGRATION_5_6)) {
            try (android.database.Cursor cursor = db.query("SELECT name, servings FROM recipes WHERE name = 'Khichdi'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Khichdi", cursor.getString(0));
                assertEquals(2, cursor.getInt(1));
            }
        }
    }

    @Test
    public void migrate6To7CreatesLabelTablesAndKeepsRecipes() throws IOException {
        try (SupportSQLiteDatabase db = helper.createDatabase(TEST_DB, 6)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, videoPlaybackPosition, isFavorite, servings) "
                    + "VALUES ('Khichdi', 'Mom', 'Main Course', '', 10, 20, 0, 0, 2)");
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(TEST_DB, 7, true, AppDatabase.MIGRATION_6_7)) {
            try (android.database.Cursor cursor = db.query("SELECT name FROM recipes WHERE name = 'Khichdi'")) {
                assertTrue(cursor.moveToFirst());
            }
            db.execSQL("INSERT INTO recipe_labels (name) VALUES ('Festival')");
            db.execSQL("INSERT INTO recipe_label_cross_ref (recipeId, labelId) "
                    + "SELECT id, (SELECT id FROM recipe_labels WHERE name = 'Festival') FROM recipes");
            // Deleting a label removes only its assignments, not the recipe.
            db.execSQL("PRAGMA foreign_keys = ON");
            db.execSQL("DELETE FROM recipe_labels WHERE name = 'Festival'");
            try (android.database.Cursor cursor = db.query("SELECT COUNT(*) FROM recipes")) {
                assertTrue(cursor.moveToFirst());
                assertEquals(1, cursor.getInt(0));
            }
            try (android.database.Cursor cursor = db.query("SELECT COUNT(*) FROM recipe_label_cross_ref")) {
                assertTrue(cursor.moveToFirst());
                assertEquals(0, cursor.getInt(0));
            }
        }
    }

    @Test
    public void migrate7To8AddsNullablePantryExpiry() throws IOException {
        String dbName = TEST_DB + "-7-8";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 7)) {
            db.execSQL("INSERT INTO pantry_items (name, quantity, isAvailable) "
                    + "VALUES ('Turmeric', '100g', 1)");
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(
                dbName, 8, true, AppDatabase.MIGRATION_7_8)) {
            // Existing rows survive with no expiry set...
            try (android.database.Cursor cursor = db.query(
                    "SELECT name, quantity, expiryDateMillis FROM pantry_items")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Turmeric", cursor.getString(0));
                assertEquals("100g", cursor.getString(1));
                assertTrue(cursor.isNull(2));
            }
            // ...and the new column accepts a value.
            db.execSQL("UPDATE pantry_items SET expiryDateMillis = 1893456000000 "
                    + "WHERE name = 'Turmeric'");
            try (android.database.Cursor cursor = db.query(
                    "SELECT expiryDateMillis FROM pantry_items WHERE name = 'Turmeric'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals(1893456000000L, cursor.getLong(0));
            }
        }
    }

    @Test
    public void migrate8To9AddsRecipeIndexes() throws IOException {
        String dbName = TEST_DB + "-8-9";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 8)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, videoPlaybackPosition, isFavorite, servings) "
                    + "VALUES ('Poha', 'Mom', 'Breakfast', '', 5, 10, 0, 1, 2)");
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(
                dbName, 9, true, AppDatabase.MIGRATION_8_9)) {
            try (android.database.Cursor cursor = db.query(
                    "SELECT name, category, isFavorite FROM recipes WHERE name = 'Poha'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Poha", cursor.getString(0));
                assertEquals("Breakfast", cursor.getString(1));
                assertEquals(1, cursor.getInt(2));
            }
        }
    }

    @Test
    public void migrate9To10AddsSearchAndGroceryIndexes() throws IOException {
        String dbName = TEST_DB + "-9-10";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 9)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, videoPlaybackPosition, isFavorite, servings) "
                    + "VALUES ('Upma', 'Mom', 'Breakfast', '', 5, 10, 0, 0, 2)");
            db.execSQL("INSERT INTO grocery_items (name, source, isPurchased, timestamp) "
                    + "VALUES ('Rava', 'Upma', 0, 1700000000000)");
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(
                dbName, 10, true, AppDatabase.MIGRATION_9_10)) {
            try (android.database.Cursor cursor = db.query(
                    "SELECT name, chef FROM recipes WHERE name = 'Upma'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Upma", cursor.getString(0));
                assertEquals("Mom", cursor.getString(1));
            }
            assertEquals(1, countRows(db, "grocery_items"));
        }
    }

    @Test
    public void migrate5To13FullChainPreservesAllData() throws IOException {
        String dbName = TEST_DB + "-5-13";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 5)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, isFavorite, videoPlaybackPosition) "
                    + "VALUES ('Khichdi', 'Mom', 'Main Course', '', 10, 20, 1, 0)");
            db.execSQL("INSERT INTO grocery_items (name, source, isPurchased, timestamp) "
                    + "VALUES ('Rice', 'Khichdi', 0, 1700000000000)");
            db.execSQL("INSERT INTO meal_plans (dayOfWeek, mealType, recipeId, recipeName) "
                    + "SELECT 'Monday', 'Dinner', id, name FROM recipes");
            db.execSQL("INSERT INTO pantry_items (name, quantity, isAvailable) "
                    + "VALUES ('Turmeric', '100g', 1)");
        }

        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(dbName, 13, true,
                AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11,
                AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13)) {
            try (android.database.Cursor cursor = db.query(
                    "SELECT name, chef, isFavorite, servings FROM recipes")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Khichdi", cursor.getString(0));
                assertEquals("Mom", cursor.getString(1));
                assertEquals(1, cursor.getInt(2));
                // Added by 5->6 with its default.
                assertEquals(2, cursor.getInt(3));
            }
            assertEquals(1, countRows(db, "grocery_items"));
            try (android.database.Cursor cursor = db.query(
                    "SELECT weekStartDate, dayOfWeek, mealType, recipeName FROM meal_plans")) {
                assertTrue(cursor.moveToFirst());
                assertEquals(MealPlanWeekUtil.getCurrentWeekStartDate(), cursor.getString(0));
                assertEquals("Monday", cursor.getString(1));
                assertEquals("Dinner", cursor.getString(2));
                assertEquals("Khichdi", cursor.getString(3));
            }
            try (android.database.Cursor cursor = db.query(
                    "SELECT name, expiryDateMillis FROM pantry_items")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Turmeric", cursor.getString(0));
                // Added by 7->8, unset for pre-existing rows.
                assertTrue(cursor.isNull(1));
            }
            // Label tables from 6->7 exist and are usable at v8.
            db.execSQL("INSERT INTO recipe_labels (name) VALUES ('Comfort')");
            db.execSQL("INSERT INTO recipe_label_cross_ref (recipeId, labelId) "
                    + "SELECT id, (SELECT id FROM recipe_labels WHERE name = 'Comfort') FROM recipes");
            assertEquals(1, countRows(db, "recipe_label_cross_ref"));
        }
    }

    @Test
    public void migrate10To11AddsNutritionAndProvenanceColumns() throws IOException {
        String dbName = TEST_DB + "-10-11";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 10)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, videoPlaybackPosition, isFavorite, servings) "
                    + "VALUES ('Dal', 'Mom', 'Main Course', '', 10, 20, 0, 1, 2)");
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(
                dbName, 11, true, AppDatabase.MIGRATION_10_11)) {
            try (android.database.Cursor cursor = db.query(
                    "SELECT name, fiber, nutritionSource, introSkipSeconds FROM recipes WHERE name = 'Dal'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Dal", cursor.getString(0));
                assertTrue(cursor.isNull(1));
                assertTrue(cursor.isNull(2));
                assertEquals(0, cursor.getInt(3));
            }
        }
    }

    @Test
    public void migrate11To12AddsCookLogColumns() throws IOException {
        String dbName = TEST_DB + "-11-12";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 11)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, videoPlaybackPosition, isFavorite, servings, introSkipSeconds) "
                    + "VALUES ('Khichdi', 'Mom', 'Main Course', '', 10, 20, 0, 1, 2, 0)");
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(
                dbName, 12, true, AppDatabase.MIGRATION_11_12)) {
            try (android.database.Cursor cursor = db.query(
                    "SELECT name, cookCount, lastCookedAtMillis FROM recipes WHERE name = 'Khichdi'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Khichdi", cursor.getString(0));
                assertEquals(0, cursor.getInt(1));
                assertEquals(0L, cursor.getLong(2));
            }
        }
    }

    @Test
    public void migrate8To12PreservesDataThroughAllSteps() throws IOException {
        String dbName = TEST_DB + "-8-12";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 8)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, videoPlaybackPosition, isFavorite, servings) "
                    + "VALUES ('Poha', 'Mom', 'Breakfast', '', 5, 10, 0, 1, 2)");
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(
                dbName, 12, true,
                AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10,
                AppDatabase.MIGRATION_10_11,
                AppDatabase.MIGRATION_11_12)) {
            try (android.database.Cursor cursor = db.query(
                    "SELECT name, cookCount, lastCookedAtMillis FROM recipes WHERE name = 'Poha'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Poha", cursor.getString(0));
                assertEquals(0, cursor.getInt(1));
                assertEquals(0L, cursor.getLong(2));
            }
        }
    }

    @Test
    public void migrate12To13KeepsLatestIdForEachConflictingSlot() throws IOException {
        String dbName = TEST_DB + "-12-13";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 12)) {
            db.execSQL("INSERT INTO meal_plans (dayOfWeek, mealType, recipeId, recipeName) "
                    + "VALUES ('Monday', 'Breakfast', 3, 'Poha')");
            db.execSQL("INSERT INTO meal_plans (dayOfWeek, mealType, recipeId, recipeName) "
                    + "VALUES ('Monday', 'Breakfast', 8, 'Upma')");
            db.execSQL("INSERT INTO meal_plans (dayOfWeek, mealType, recipeId, recipeName) "
                    + "VALUES ('Monday', 'Lunch', 9, 'Dal')");
            db.execSQL("INSERT INTO meal_plans (dayOfWeek, mealType, recipeId, recipeName) "
                    + "VALUES ('Thursday', 'Dinner', 4, 'Older dinner')");
            db.execSQL("INSERT INTO meal_plans (dayOfWeek, mealType, recipeId, recipeName) "
                    + "VALUES ('Thursday', 'Dinner', 6, 'Latest dinner')");
        }

        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(
                dbName, 13, true, AppDatabase.MIGRATION_12_13)) {
            try (android.database.Cursor cursor = db.query(
                    "SELECT weekStartDate, dayOfWeek, mealType, recipeId, recipeName "
                            + "FROM meal_plans WHERE dayOfWeek = 'Monday' AND mealType = 'Breakfast'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals(MealPlanWeekUtil.getCurrentWeekStartDate(), cursor.getString(0));
                assertEquals("Monday", cursor.getString(1));
                assertEquals("Breakfast", cursor.getString(2));
                assertEquals(8, cursor.getInt(3));
                assertEquals("Upma", cursor.getString(4));
                assertFalse(cursor.moveToNext());
            }
            try (android.database.Cursor cursor = db.query(
                    "SELECT recipeId, recipeName FROM meal_plans "
                            + "WHERE dayOfWeek = 'Thursday' AND mealType = 'Dinner'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals(6, cursor.getInt(0));
                assertEquals("Latest dinner", cursor.getString(1));
                assertFalse(cursor.moveToNext());
            }
            assertEquals(3, countRows(db, "meal_plans"));
            try {
                db.execSQL("INSERT INTO meal_plans "
                        + "(weekStartDate, dayOfWeek, mealType, recipeId, recipeName) "
                        + "SELECT weekStartDate, dayOfWeek, mealType, 100, 'Duplicate' "
                        + "FROM meal_plans WHERE mealType = 'Breakfast'");
                throw new AssertionError("Expected the week/day/meal unique index to reject a duplicate");
            } catch (SQLiteConstraintException expected) {
                // The migrated composite index enforces one plan per slot.
            }
        }
    }

    @Test
    public void migrate5ToCurrentPreservesAllUserData() throws IOException {
        String dbName = TEST_DB + "-5-current";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 5)) {
            db.execSQL("INSERT INTO recipes (id, name, chef, category, secretTip, videoPath, videoPlaybackPosition, isFavorite, ingredients, instructions, calories, prepTimeMinutes, cookTimeMinutes) "
                    + "VALUES (7, 'Khichdi', 'Mom', 'Main Course', 'Roast the dal first', '', 42, 1, 'Rice, Dal', 'Pressure cook', '320', 10, 20)");
            db.execSQL("INSERT INTO recipes (id, name, chef, category, videoPath, videoPlaybackPosition, isFavorite, prepTimeMinutes, cookTimeMinutes) "
                    + "VALUES (9, 'Poha', 'Dad', 'Breakfast', '', 0, 0, 5, 10)");
            db.execSQL("INSERT INTO pantry_items (id, name, quantity, isAvailable) "
                    + "VALUES (3, 'Turmeric', '100g', 1)");
            db.execSQL("INSERT INTO grocery_items (id, name, source, isPurchased, timestamp) "
                    + "VALUES (4, 'Rice', 'Khichdi', 1, 1700000000000)");
            db.execSQL("INSERT INTO meal_plans (id, dayOfWeek, mealType, recipeId, recipeName) "
                    + "VALUES (5, 'Monday', 'Dinner', 7, 'Khichdi')");
        }

        // The list the app registers in getInstance(), so a new migration is covered automatically.
        int currentVersion =
                AppDatabase.ALL_MIGRATIONS[AppDatabase.ALL_MIGRATIONS.length - 1].endVersion;
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(
                dbName, currentVersion, true, AppDatabase.ALL_MIGRATIONS)) {
            assertUserDataPreserved(db);
        }

        // Open the same file with the real database class and no destructive fallback. Room
        // throws here if the list above does not reach the version declared on AppDatabase.
        AppDatabase appDatabase = Room.databaseBuilder(
                        InstrumentationRegistry.getInstrumentation().getTargetContext(),
                        AppDatabase.class,
                        dbName)
                .addMigrations(AppDatabase.ALL_MIGRATIONS)
                .build();
        try {
            SupportSQLiteDatabase db = appDatabase.getOpenHelper().getWritableDatabase();
            assertEquals(currentVersion, db.getVersion());
            assertUserDataPreserved(db);
        } finally {
            appDatabase.close();
        }
    }

    @Test
    public void migrate13To14KeepsValidPlansAndCleansOnlyOrphans() throws IOException {
        String dbName = TEST_DB + "-13-14";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 13)) {
            db.execSQL("INSERT INTO recipes (id, name, chef, category, videoPath, prepTimeMinutes, "
                    + "cookTimeMinutes, videoPlaybackPosition, isFavorite, servings, introSkipSeconds, "
                    + "cookCount, lastCookedAtMillis) VALUES (7, 'Dal', 'Mom', 'Dinner', '', 1, 2, 0, 0, 2, 0, 0, 0)");
            db.execSQL("INSERT INTO meal_plans VALUES (11, '2026-12-21', 'Monday', 'Dinner', 7, 'Dal')");
            db.execSQL("INSERT INTO meal_plans VALUES (12, '2026-12-28', 'Tuesday', 'Lunch', 7, 'Dal')");
            db.execSQL("INSERT INTO meal_plans VALUES (99, '2026-12-21', 'Wednesday', 'Lunch', 900, 'Missing')");
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(dbName, 16, true, AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16)) {
            assertEquals(2, countRows(db, "meal_plans"));
            try (android.database.Cursor cursor = db.query(
                    "SELECT id, dayOfWeek, mealType, recipeId, recipeName, weekStartDate FROM meal_plans ORDER BY id")) {
                assertTrue(cursor.moveToFirst());
                assertEquals(11, cursor.getInt(0));
                assertEquals("Monday", cursor.getString(1));
                assertEquals("Dinner", cursor.getString(2));
                assertEquals(7, cursor.getInt(3));
                assertEquals("Dal", cursor.getString(4));
                assertEquals("2026-12-21", cursor.getString(5));
                assertTrue(cursor.moveToNext());
                assertEquals(12, cursor.getInt(0));
                assertEquals("2026-12-28", cursor.getString(5));
                assertFalse(cursor.moveToNext());
            }
            try (android.database.Cursor cursor = db.query("PRAGMA foreign_key_check")) {
                assertFalse(cursor.moveToFirst());
            }
            db.execSQL("PRAGMA foreign_keys = ON");
            try {
                db.execSQL("INSERT INTO meal_plans (dayOfWeek, mealType, recipeId, recipeName) "
                        + "VALUES ('Friday', 'Dinner', 900, 'Missing')");
                fail("An orphan meal plan must be rejected");
            } catch (SQLiteConstraintException expected) {
                // Expected: only existing recipe IDs can be inserted.
            }
            db.execSQL("INSERT INTO meal_plans (dayOfWeek, mealType, recipeId, recipeName) "
                    + "VALUES ('Friday', 'Dinner', 7, 'Dal')");
            try (android.database.Cursor cursor = db.query("SELECT MAX(id) FROM meal_plans")) {
                assertTrue(cursor.moveToFirst());
                assertTrue(cursor.getInt(0) > 99);
            }
            db.execSQL("DELETE FROM recipes WHERE id = 7");
            assertEquals(0, countRows(db, "meal_plans"));
        }
    }

    /** Checks the rows seeded by migrate5ToCurrentPreservesAllUserData, value by value. */
    @Test public void migrate15To16AddsMealPlanIndexes() throws IOException { String dbName = TEST_DB + "-14-15"; try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 15)) { db.execSQL("INSERT INTO recipes (id, name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, videoPlaybackPosition, isFavorite, servings, introSkipSeconds, cookCount, lastCookedAtMillis) VALUES (7, 'Dal', 'Mom', 'Dinner', '', 1, 2, 0, 0, 2, 0, 0, 0)"); db.execSQL("INSERT INTO meal_plans VALUES (11, '2026-12-21', 'Monday', 'Dinner', 7, 'Dal')"); } try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(dbName, 16, true, AppDatabase.MIGRATION_15_16)) { assertEquals(1, countRows(db, "meal_plans")); try (android.database.Cursor cursor = db.query("SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = 'meal_plans'")) { java.util.Set<String> indexes = new java.util.HashSet<>(); while (cursor.moveToNext()) indexes.add(cursor.getString(0)); assertTrue(indexes.contains("index_meal_plans_dayOfWeek")); assertTrue(indexes.contains("index_meal_plans_recipeId")); } } } private static void assertUserDataPreserved(SupportSQLiteDatabase db) {
        assertEquals(2, countRows(db, "recipes"));
        try (android.database.Cursor cursor = db.query(
                "SELECT name, chef, category, secretTip, videoPlaybackPosition, isFavorite, ingredients, instructions, calories, prepTimeMinutes, cookTimeMinutes, servings, cookCount FROM recipes WHERE id = 7")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("Khichdi", cursor.getString(0));
            assertEquals("Mom", cursor.getString(1));
            assertEquals("Main Course", cursor.getString(2));
            assertEquals("Roast the dal first", cursor.getString(3));
            assertEquals(42, cursor.getInt(4));
            assertEquals(1, cursor.getInt(5));
            assertEquals("Rice, Dal", cursor.getString(6));
            assertEquals("Pressure cook", cursor.getString(7));
            assertEquals("320", cursor.getString(8));
            assertEquals(10, cursor.getInt(9));
            assertEquals(20, cursor.getInt(10));
            // Columns added on the way get their defaults.
            assertEquals(2, cursor.getInt(11));
            assertEquals(0, cursor.getInt(12));
        }

        assertEquals(1, countRows(db, "pantry_items"));
        try (android.database.Cursor cursor = db.query(
                "SELECT name, quantity, isAvailable, expiryDateMillis FROM pantry_items WHERE id = 3")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("Turmeric", cursor.getString(0));
            assertEquals("100g", cursor.getString(1));
            assertEquals(1, cursor.getInt(2));
            assertTrue(cursor.isNull(3));
        }

        assertEquals(1, countRows(db, "grocery_items"));
        try (android.database.Cursor cursor = db.query(
                "SELECT name, source, isPurchased, timestamp FROM grocery_items WHERE id = 4")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("Rice", cursor.getString(0));
            assertEquals("Khichdi", cursor.getString(1));
            assertEquals(1, cursor.getInt(2));
            assertEquals(1700000000000L, cursor.getLong(3));
        }

        assertEquals(1, countRows(db, "meal_plans"));
        // The planned meal still points at its recipe.
        try (android.database.Cursor cursor = db.query(
                "SELECT m.dayOfWeek, m.mealType, m.recipeName, r.name FROM meal_plans m JOIN recipes r ON r.id = m.recipeId WHERE m.id = 5")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("Monday", cursor.getString(0));
            assertEquals("Dinner", cursor.getString(1));
            assertEquals("Khichdi", cursor.getString(2));
            assertEquals("Khichdi", cursor.getString(3));
        }
    }

    @Test
    public void migrate14To15RepairsMissingPantryExpiryIndex() throws IOException {
        String dbName = TEST_DB + "-14-15-missing-index";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 14)) {
            db.execSQL("DROP INDEX IF EXISTS `index_pantry_items_expiryDateMillis`");
        }

        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(
                dbName, 15, true, AppDatabase.MIGRATION_14_15)) {
            try (android.database.Cursor cursor = db.query(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' "
                            + "AND name = 'index_pantry_items_expiryDateMillis'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals(1, cursor.getInt(0));
            }
        }
    }

    private static int countRows(SupportSQLiteDatabase db, String table) {
        try (android.database.Cursor cursor = db.query("SELECT COUNT(*) FROM " + table)) {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        }
    }
}
