// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.room.Room;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class MealPlanMigrationJvmTest {

    @Test
    public void actualRoomOpenMigratesExportedV12SchemaAndEnforcesForeignKey() throws Exception {
        verifyMigration(12);
    }

    @Test
    public void actualRoomOpenMigratesMasterV13AndPreservesWeekDates() throws Exception {
        verifyMigration(13);
    }

    private void verifyMigration(int version) throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        String name = "meal-plan-room-migration-test-" + version;
        context.deleteDatabase(name);
        try {
            // Seed a real file using the previously exported schema, not a copy of
            // the new migration SQL. Opening it through Room validates schema v14.
            Path schema = Paths.get("schemas", "com.example.annapurna.AppDatabase", version + ".json");
            if (!Files.exists(schema)) schema = Paths.get("app").resolve(schema);
            JSONObject database = new JSONObject(Files.readString(schema)).getJSONObject("database");
            try (SQLiteDatabase old = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)) {
                JSONArray entities = database.getJSONArray("entities");
                for (int i = 0; i < entities.length(); i++) {
                    JSONObject entity = entities.getJSONObject(i);
                    String table = entity.getString("tableName");
                    old.execSQL(entity.getString("createSql").replace("${TABLE_NAME}", table));
                    JSONArray indices = entity.optJSONArray("indices");
                    if (indices != null) {
                        for (int j = 0; j < indices.length(); j++) {
                            old.execSQL(indices.getJSONObject(j).getString("createSql")
                                    .replace("${TABLE_NAME}", table));
                        }
                    }
                }
                JSONArray setup = database.getJSONArray("setupQueries");
                for (int i = 0; i < setup.length(); i++) old.execSQL(setup.getString(i));
                old.setVersion(database.getInt("version"));
                old.execSQL("INSERT INTO recipes (id, name, chef, category, videoPath, prepTimeMinutes, "
                        + "cookTimeMinutes, videoPlaybackPosition, isFavorite, servings, introSkipSeconds, "
                        + "cookCount, lastCookedAtMillis) VALUES (7, 'Dal', 'Mom', 'Dinner', '', 1, 2, 0, 0, 2, 0, 0, 0)");
                if (version == 12) {
                    old.execSQL("INSERT INTO meal_plans VALUES (11, 'Monday', 'Dinner', 7, 'Dal')");
                    old.execSQL("INSERT INTO meal_plans VALUES (99, 'Tuesday', 'Dinner', 999, 'Missing')");
                } else {
                    old.execSQL("INSERT INTO meal_plans VALUES (11, '2026-12-21', 'Monday', 'Dinner', 7, 'Dal')");
                    old.execSQL("INSERT INTO meal_plans VALUES (12, '2026-12-28', 'Monday', 'Dinner', 7, 'Dal')");
                    old.execSQL("INSERT INTO meal_plans VALUES (99, '2026-12-21', 'Tuesday', 'Dinner', 999, 'Missing')");
                }
            }

            AppDatabase migrated = Room.databaseBuilder(context, AppDatabase.class, name)
                    .addMigrations(AppDatabase.ALL_MIGRATIONS).allowMainThreadQueries().build();
            try {
                List<MealPlanEntity> plans = migrated.mealPlanDao().getAllMealPlansList();
                assertEquals(version == 12 ? 1 : 2, plans.size());
                String firstWeek = version == 12 ? MealPlanWeekUtil.getCurrentWeekStartDate() : "2026-12-21";
                MealPlanEntity first = migrated.mealPlanDao().getMealPlan(firstWeek, "Monday", "Dinner");
                assertEquals(11, first.getId());
                assertEquals(7, first.getRecipeId());
                assertEquals(firstWeek, first.getWeekStartDate());
                if (version == 13) {
                    assertEquals(12, migrated.mealPlanDao().getMealPlan(
                            "2026-12-28", "Monday", "Dinner").getId());
                }
                assertFalse(migrated.mealPlanDao().insertIfRecipeExists(
                        new MealPlanEntity("Tuesday", "Dinner", 999, "Missing")));
                long newId = migrated.mealPlanDao().insertOrUpdateMealPlan(
                        new MealPlanEntity("Friday", "Dinner", 7, "Dal"));
                assertTrue(newId > 99);
                migrated.recipeDao().deleteRecipe(migrated.recipeDao().getRecipeByIdDirect(7));
                assertTrue(migrated.mealPlanDao().getAllMealPlansList().isEmpty());
            } finally {
                migrated.close();
            }
        } finally {
            context.deleteDatabase(name);
        }
    }
}
