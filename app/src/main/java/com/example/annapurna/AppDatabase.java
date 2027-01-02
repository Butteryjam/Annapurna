// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

@Database(
        entities = {RecipeEntity.class, GroceryItemEntity.class, MealPlanEntity.class, PantryItemEntity.class,
                RecipeLabelEntity.class, RecipeLabelCrossRef.class},
        version = 17,
        exportSchema = true
)
public abstract class AppDatabase extends RoomDatabase {

    private static final String TAG = "AppDatabase";

    public abstract RecipeDao recipeDao();
    public abstract GroceryDao groceryDao();
    public abstract MealPlanDao mealPlanDao();
    public abstract PantryDao pantryDao();
    public abstract RecipeLabelDao recipeLabelDao();

    public static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE recipes ADD COLUMN servings INTEGER NOT NULL DEFAULT 2");
        }
    };

    public static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `recipe_labels` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT COLLATE NOCASE)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_recipe_labels_name` ON `recipe_labels` (`name`)");
            database.execSQL("CREATE TABLE IF NOT EXISTS `recipe_label_cross_ref` (`recipeId` INTEGER NOT NULL, `labelId` INTEGER NOT NULL, PRIMARY KEY(`recipeId`, `labelId`), FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`labelId`) REFERENCES `recipe_labels`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_label_cross_ref_labelId` ON `recipe_label_cross_ref` (`labelId`)");
        }
    };

    public static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE pantry_items ADD COLUMN expiryDateMillis INTEGER");
        }
    };

    public static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipes_category` ON `recipes` (`category`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipes_isFavorite` ON `recipes` (`isFavorite`)");
        }
    };

    public static final Migration MIGRATION_9_10 = new Migration(9, 10) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipes_name` ON `recipes` (`name`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipes_chef` ON `recipes` (`chef`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_grocery_items_isPurchased` ON `grocery_items` (`isPurchased`)");
        }
    };

    public static final Migration MIGRATION_10_11 = new Migration(10, 11) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE recipes ADD COLUMN fiber TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN sugar TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN sodium TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN saturatedFat TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN servingWeightGrams TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN nutritionSource TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN sourceLanguage TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN originalName TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN originalIngredients TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN originalInstructions TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN cookware TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN dietaryTags TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN yieldText TEXT");
            database.execSQL("ALTER TABLE recipes ADD COLUMN introSkipSeconds INTEGER NOT NULL DEFAULT 0");
        }
    };

    public static final Migration MIGRATION_11_12 = new Migration(11, 12) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE recipes ADD COLUMN cookCount INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE recipes ADD COLUMN lastCookedAtMillis INTEGER NOT NULL DEFAULT 0");
        }
    };

    public static final Migration MIGRATION_12_13 = new Migration(12, 13) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE meal_plans ADD COLUMN weekStartDate TEXT DEFAULT '1970-01-05'");
            database.execSQL("UPDATE meal_plans SET weekStartDate = date('now', 'localtime', '-' || "
                    + "((CAST(strftime('%w', 'now', 'localtime') AS INTEGER) + 6) % 7) || ' days')");
            // Legacy rows could contain multiple recipes for one slot. The largest id is the
            // most recently inserted plan, so keep it as the deterministic winner before adding
            // the one plan per slot constraint.
            database.execSQL("DELETE FROM meal_plans WHERE id NOT IN ("
                    + "SELECT MAX(id) FROM meal_plans GROUP BY weekStartDate, dayOfWeek, mealType)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_meal_plans_weekStartDate_dayOfWeek_mealType` "
                    + "ON `meal_plans` (`weekStartDate`, `dayOfWeek`, `mealType`)");
        }
    };

    public static final Migration MIGRATION_13_14 = new Migration(13, 14) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_pantry_items_expiryDateMillis` ON `pantry_items` (`expiryDateMillis`)");
        }
    };

    public static final Migration MIGRATION_15_16 = new Migration(15, 16) {         @Override         public void migrate(@NonNull SupportSQLiteDatabase database) {             database.execSQL("CREATE TABLE IF NOT EXISTS `meal_plans_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `weekStartDate` TEXT DEFAULT '1970-01-05', `dayOfWeek` TEXT, `mealType` TEXT, `recipeId` INTEGER NOT NULL, `recipeName` TEXT, FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"); database.execSQL("INSERT INTO `meal_plans_new` (`id`, `weekStartDate`, `dayOfWeek`, `mealType`, `recipeId`, `recipeName`) SELECT `id`, `weekStartDate`, `dayOfWeek`, `mealType`, `recipeId`, `recipeName` FROM `meal_plans` WHERE `recipeId` IN (SELECT `id` FROM `recipes`)"); database.execSQL("UPDATE sqlite_sequence SET seq = MAX(seq, COALESCE((SELECT seq FROM sqlite_sequence WHERE name = 'meal_plans'), 0)) WHERE name = 'meal_plans_new'"); database.execSQL("INSERT INTO sqlite_sequence (name, seq) SELECT 'meal_plans_new', seq FROM sqlite_sequence WHERE name = 'meal_plans' AND NOT EXISTS (SELECT 1 FROM sqlite_sequence WHERE name = 'meal_plans_new')"); database.execSQL("DROP TABLE `meal_plans`"); database.execSQL("ALTER TABLE `meal_plans_new` RENAME TO `meal_plans`"); database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_meal_plans_weekStartDate_dayOfWeek_mealType` ON `meal_plans` (`weekStartDate`, `dayOfWeek`, `mealType`)"); database.execSQL("CREATE INDEX IF NOT EXISTS `index_meal_plans_dayOfWeek` ON `meal_plans` (`dayOfWeek`)");             database.execSQL("CREATE INDEX IF NOT EXISTS `index_meal_plans_recipeId` ON `meal_plans` (`recipeId`)"); database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipes_category` ON `recipes` (`category`)"); database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipes_isFavorite` ON `recipes` (`isFavorite`)"); database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipes_name` ON `recipes` (`name`)"); database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipes_chef` ON `recipes` (`chef`)"); database.execSQL("CREATE INDEX IF NOT EXISTS `index_grocery_items_isPurchased` ON `grocery_items` (`isPurchased`)"); database.execSQL("CREATE INDEX IF NOT EXISTS `index_pantry_items_expiryDateMillis` ON `pantry_items` (`expiryDateMillis`)"); database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_recipe_labels_name` ON `recipe_labels` (`name`)"); database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_label_cross_ref_labelId` ON `recipe_label_cross_ref` (`labelId`)");         }     };      /** Every migration the app registers, oldest first. The migration tests use this same list. */
    /** Repairs databases that reached v14 without the pantry expiry index. */
    public static final Migration MIGRATION_14_15 = new Migration(14, 15) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_pantry_items_expiryDateMillis` ON `pantry_items` (`expiryDateMillis`)");
        }
    };
    /** Adds the last-updated time. Existing recipes get 0, so no date is shown for them. */
    public static final Migration MIGRATION_16_17 = new Migration(16, 17) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE recipes ADD COLUMN updatedAtMillis INTEGER NOT NULL DEFAULT 0");
        }
    };
    /** Every migration the app registers, oldest first. The migration tests use this same list. */
    static final Migration[] ALL_MIGRATIONS = {
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_13_14,
            MIGRATION_14_15,
            MIGRATION_15_16,
            MIGRATION_16_17
    };

    private static volatile AppDatabase INSTANCE;

    public static AppDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    "annapurna_database"
                            )
                            .addMigrations(ALL_MIGRATIONS)
                            .build();
                }
            }
        }
        return INSTANCE;
    }

    /**
     * Executes periodic SQLite WAL checkpointing to compact the database file.
     */
    public void performDatabaseMaintenance() {
        try {
            getOpenHelper().getWritableDatabase().execSQL("PRAGMA wal_checkpoint(FULL);");
        } catch (Exception e) {
            AppLog.warn(TAG, "WAL checkpoint skipped", e);
        }
    }
}
