// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.os.Looper;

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

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.Callable;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class MainActivityDeleteUndoTest {

    private AppDatabase db;

    @Before
    public void setUp() throws Exception {
        db = AppDatabase.getInstance(RuntimeEnvironment.getApplication());
        offMain(() -> { db.clearAllTables(); return null; });
    }

    @After
    public void tearDown() throws Exception {
        offMain(() -> { db.clearAllTables(); return null; });
    }

    @Test
    public void deletesRecipeWhenListHasNotLoaded() throws Exception {
        RecipeEntity recipe = insert("Dal");
        try (ActivityController<MainActivity> controller =
                     Robolectric.buildActivity(MainActivity.class)) {
            MainActivity activity = controller.setup().get();
            Field list = MainActivity.class.getDeclaredField("fullRecipeList");
            list.setAccessible(true);
            ((List<?>) list.get(activity)).clear();

            call(activity, "handleRecipeDeletedWithUndo", int.class, recipe.getId());

            awaitCount(0);
        }
    }

    @Test
    public void secondDeleteKeepsItsPhotoForUndo() throws Exception {
        RecipeEntity first = insert("Dal");
        File dir = new File(RuntimeEnvironment.getApplication().getFilesDir(),
                MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS);
        assertTrue(dir.mkdirs() || dir.isDirectory());
        File photo = new File(dir, "second.jpg");
        assertTrue(photo.createNewFile() || photo.exists());
        // Older than the cleanup grace period.
        assertTrue(photo.setLastModified(System.currentTimeMillis() - 3 * 60 * 60 * 1000L));
        RecipeEntity second = new RecipeEntity("Rice", "Chef", "Lunch", "");
        second.setThumbnailUrl("file://" + photo.getAbsolutePath());
        second.setId(offMain(() -> (int) db.recipeDao().insertRecipe(second)));

        try (ActivityController<MainActivity> controller =
                     Robolectric.buildActivity(MainActivity.class)) {
            MainActivity activity = controller.setup().get();
            call(activity, "deleteRecipeWithUndo", RecipeEntity.class, first);
            awaitCount(1);
            call(activity, "deleteRecipeWithUndo", RecipeEntity.class, second);
            awaitCount(0);

            // Give a wrongly triggered cleanup time to run.
            for (int i = 0; i < 40; i++) {
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                Thread.sleep(25);
            }
            assertTrue(photo.exists());
        }
    }

    private RecipeEntity insert(String name) throws Exception {
        RecipeEntity recipe = new RecipeEntity(name, "Chef", "Lunch", "");
        recipe.setId(offMain(() -> (int) db.recipeDao().insertRecipe(recipe)));
        return recipe;
    }

    private static void call(Object target, String name, Class<?> type, Object arg)
            throws Exception {
        Method method = MainActivity.class.getDeclaredMethod(name, type);
        method.setAccessible(true);
        method.invoke(target, arg);
    }

    private void awaitCount(int expected) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        int count;
        do {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            count = offMain(() -> db.recipeDao().getAllRecipesList().size());
            Thread.sleep(25);
        } while (count != expected && System.currentTimeMillis() < deadline);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue("Expected " + expected + " recipes", count == expected);
    }

    private static <T> T offMain(Callable<T> work) throws Exception {
        java.util.concurrent.ExecutorService executor =
                java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            return executor.submit(work).get();
        } finally {
            executor.shutdown();
        }
    }
}
