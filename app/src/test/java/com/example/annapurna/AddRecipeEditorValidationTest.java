// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/**
 * Editor audit regressions: bounded numeric parsing, plain text in the video
 * link field, and the wiring that keeps restored edits and a single save.
 */
public class AddRecipeEditorValidationTest {

    @Test
    public void emptyNumericTextKeepsDefaultBehaviour() {
        assertEquals(0, AddRecipeActivity.parseBoundedIntOrInvalid("", 1, AddRecipeActivity.MAX_SERVINGS));
        assertEquals(0, AddRecipeActivity.parseBoundedIntOrInvalid("   ", 0, AddRecipeActivity.MAX_TIME_MINUTES));
        assertEquals(0, AddRecipeActivity.parseBoundedIntOrInvalid(null, 0, AddRecipeActivity.MAX_TIME_MINUTES));
    }

    @Test
    public void servingsRangeIsOneToFifty() {
        assertEquals(1, AddRecipeActivity.parseBoundedIntOrInvalid("1", 1, AddRecipeActivity.MAX_SERVINGS));
        assertEquals(50, AddRecipeActivity.parseBoundedIntOrInvalid("50", 1, AddRecipeActivity.MAX_SERVINGS));
        assertEquals(-1, AddRecipeActivity.parseBoundedIntOrInvalid("0", 1, AddRecipeActivity.MAX_SERVINGS));
        assertEquals(-1, AddRecipeActivity.parseBoundedIntOrInvalid("51", 1, AddRecipeActivity.MAX_SERVINGS));
    }

    @Test
    public void timeRangeAllowsZeroUpToOneWeek() {
        assertEquals(0, AddRecipeActivity.parseBoundedIntOrInvalid("0", 0, AddRecipeActivity.MAX_TIME_MINUTES));
        assertEquals(10080, AddRecipeActivity.parseBoundedIntOrInvalid("10080", 0, AddRecipeActivity.MAX_TIME_MINUTES));
        assertEquals(-1, AddRecipeActivity.parseBoundedIntOrInvalid("10081", 0, AddRecipeActivity.MAX_TIME_MINUTES));
    }

    @Test
    public void overflowAndInvalidNumericTextAreRejected() {
        assertEquals(-1, AddRecipeActivity.parseBoundedIntOrInvalid("9999999999", 0, AddRecipeActivity.MAX_TIME_MINUTES));
        assertEquals(-1, AddRecipeActivity.parseBoundedIntOrInvalid("99999999999999999999999", 1, AddRecipeActivity.MAX_SERVINGS));
        assertEquals(-1, AddRecipeActivity.parseBoundedIntOrInvalid("-5", 0, AddRecipeActivity.MAX_TIME_MINUTES));
        assertEquals(-1, AddRecipeActivity.parseBoundedIntOrInvalid("1.5", 1, AddRecipeActivity.MAX_SERVINGS));
        assertEquals(-1, AddRecipeActivity.parseBoundedIntOrInvalid("abc", 0, AddRecipeActivity.MAX_TIME_MINUTES));
        assertEquals(30, AddRecipeActivity.parseBoundedIntOrInvalid(" 30 ", 0, AddRecipeActivity.MAX_TIME_MINUTES));
    }

    @Test
    public void onlyHttpUrlsCountAsWebVideoLinks() {
        assertTrue(AddRecipeActivity.isHttpWebUrl("https://www.youtube.com/watch?v=abc"));
        assertTrue(AddRecipeActivity.isHttpWebUrl("http://example.com/recipe"));
        assertFalse(AddRecipeActivity.isHttpWebUrl(""));
        assertFalse(AddRecipeActivity.isHttpWebUrl(null));
        assertFalse(AddRecipeActivity.isHttpWebUrl("grandma special curry"));
        assertFalse(AddRecipeActivity.isHttpWebUrl("file:///storage/video.mp4"));
        assertFalse(AddRecipeActivity.isHttpWebUrl("content://media/video/1"));
    }

    private static String readMainSource(String fileName) throws Exception {
        File dir = new File(System.getProperty("user.dir"));
        for (int i = 0; i < 6 && dir != null; i++, dir = dir.getParentFile()) {
            File candidate = new File(dir, "app/src/main/java/com/example/annapurna/" + fileName);
            if (candidate.isFile()) {
                return new String(Files.readAllBytes(candidate.toPath()), StandardCharsets.UTF_8);
            }
            candidate = new File(dir, "src/main/java/com/example/annapurna/" + fileName);
            if (candidate.isFile()) {
                return new String(Files.readAllBytes(candidate.toPath()), StandardCharsets.UTF_8);
            }
        }
        throw new AssertionError("source not found: " + fileName);
    }

    @Test
    public void restoredFormAndMissingRecipeWiringIsPresent() throws Exception {
        String activity = readMainSource("AddRecipeActivity.java");
        assertTrue(activity.contains("STATE_FORM_RESTORED"));
        assertTrue(activity.contains("STATE_INITIAL_SNAPSHOT"));
        assertTrue(activity.contains("STATE_CATEGORY_POSITION"));
        assertTrue(activity.contains("STATE_DIFFICULTY_POSITION"));
        assertTrue(activity.contains("R.string.toast_recipe_not_found"));
        assertTrue(activity.contains("binding.editPrepTime"));
        assertTrue(activity.contains("nutritionSection.editCalories"));
    }

    @Test
    public void saveGuardAndDuplicateCancelWiringIsPresent() throws Exception {
        String activity = readMainSource("AddRecipeActivity.java");
        String dialog = readMainSource("AddRecipeDialogHelper.java");
        assertTrue(activity.contains("if (saveInFlight)"));
        assertTrue(activity.contains("binding.btnSaveRecipe.setEnabled(!inFlight)"));
        assertTrue(dialog.contains("Runnable onCancel"));
        assertTrue(dialog.contains("setOnCancelListener"));
    }
}
