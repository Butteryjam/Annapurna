// SPDX-License-Identifier: MIT
package com.example.annapurna;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RecipeDetailHelperTest {

    @Test
    public void bulkMarkdownKeepsOrderAndOmitsPrivateFields() {
        RecipeEntity second = new RecipeEntity("भात", "", "", "/private/video");
        second.setInstructions("Steam");
        assertEquals("# Dal Tadka\n\n## सामग्री\n\n- 1 cup dal\n- 2 tomatoes\n\n"
                        + "## Steps\n\nBoil.\n\nTemper.\n\n---\n\n# भात\n\n## Steps\n\nSteam\n",
                RecipeDetailHelper.buildBulkMarkdown(Arrays.asList(fullRecipe(), second), "सामग्री", "Steps"));
    }

    @Test
    public void bulkMarkdownHandlesEmptySelectionAndMissingSteps() {
        assertEquals("", RecipeDetailHelper.buildBulkMarkdown(Collections.emptyList(), "Items", "Steps"));
        RecipeEntity recipe = fullRecipe();
        recipe.setInstructions(" ");
        assertEquals("# Dal Tadka\n\n## Items\n\n- 1 cup dal\n- 2 tomatoes\n",
                RecipeDetailHelper.buildBulkMarkdown(Collections.singletonList(recipe), "Items", "Steps"));
    }

    private static RecipeEntity fullRecipe() {
        RecipeEntity recipe = new RecipeEntity("Dal Tadka", "Mom", "Main Course", "https://example.com/dal");
        recipe.setId(42);
        recipe.setSecretTip("Ghee last");
        recipe.setOccasion("Diwali");
        recipe.setCookingNotes("Soak overnight");
        recipe.setIngredients("1 cup dal\n2 tomatoes");
        recipe.setInstructions("Boil.\nTemper.");
        recipe.setCalories("300");
        recipe.setProtein("12");
        recipe.setCarbs("40");
        recipe.setFats("9");
        recipe.setPrepTimeMinutes(10);
        recipe.setCookTimeMinutes(25);
        recipe.setDifficulty("Medium");
        recipe.setServings(4);
        recipe.setFavorite(true);
        recipe.setVideoSource(LinkParserUtil.SOURCE_YOUTUBE);
        recipe.setThumbnailUrl("https://example.com/thumb.jpg");
        recipe.setVideoPlaybackPosition(12345L);
        recipe.setLabelNames(Collections.singletonList("Festive"));
        return recipe;
    }

    @Test
    public void duplicateOf_copiesFieldsButResetsIdentityState() {
        RecipeEntity source = fullRecipe();
        RecipeEntity copy = RecipeDetailHelper.duplicateOf(source, "Dal Tadka (copy)");

        assertEquals(0, copy.getId());
        assertEquals("Dal Tadka (copy)", copy.getName());
        assertEquals("Mom", copy.getChef());
        assertEquals("Main Course", copy.getCategory());
        assertEquals("https://example.com/dal", copy.getVideoPath());
        assertEquals("Ghee last", copy.getSecretTip());
        assertEquals("Diwali", copy.getOccasion());
        assertEquals("Soak overnight", copy.getCookingNotes());
        assertEquals("1 cup dal\n2 tomatoes", copy.getIngredients());
        assertEquals("Boil.\nTemper.", copy.getInstructions());
        assertEquals("300", copy.getCalories());
        assertEquals("12", copy.getProtein());
        assertEquals("40", copy.getCarbs());
        assertEquals("9", copy.getFats());
        assertEquals(10, copy.getPrepTimeMinutes());
        assertEquals(25, copy.getCookTimeMinutes());
        assertEquals("Medium", copy.getDifficulty());
        assertEquals(4, copy.getServings());
        assertEquals(LinkParserUtil.SOURCE_YOUTUBE, copy.getVideoSource());
        assertEquals("https://example.com/thumb.jpg", copy.getThumbnailUrl());
        // Reset, matching the previous inline copy: not a favourite, no
        // playback position, and label assignments are not carried over.
        assertFalse(copy.isFavorite());
        assertEquals(0L, copy.getVideoPlaybackPosition());
        assertTrue(copy.getLabelNames().isEmpty());
    }

    @Test
    public void duplicateOf_nullSourceReturnsNull() {
        assertNull(RecipeDetailHelper.duplicateOf(null, "copy"));
    }

    @Test
    public void clampHelpers_keepValuesInRange() {
        assertEquals(1, RecipeDetailHelper.clampServingCount(0));
        assertEquals(50, RecipeDetailHelper.clampServingCount(99));
        assertEquals(4, RecipeDetailHelper.clampServingCount(4));
        assertEquals(0, RecipeDetailHelper.clampStepIndex(-3, 5));
        assertEquals(4, RecipeDetailHelper.clampStepIndex(9, 5));
        assertEquals(2, RecipeDetailHelper.clampStepIndex(2, 5));
        assertEquals(0, RecipeDetailHelper.clampStepIndex(2, 0));
    }

    @Test
    public void servingsForMultiplier_scalesRoundsUpAndStopsAtLimits() {
        assertEquals(2, RecipeDetailHelper.servingsForMultiplier(4, 0.5));
        assertEquals(4, RecipeDetailHelper.servingsForMultiplier(4, 1));
        assertEquals(8, RecipeDetailHelper.servingsForMultiplier(4, 2));
        assertEquals(12, RecipeDetailHelper.servingsForMultiplier(4, 3));
        // Half of 3 is 1.5, which rounds up; half of 1 stays at 1.
        assertEquals(2, RecipeDetailHelper.servingsForMultiplier(3, 0.5));
        assertEquals(1, RecipeDetailHelper.servingsForMultiplier(1, 0.5));
        assertEquals(50, RecipeDetailHelper.servingsForMultiplier(20, 3));
        // A recipe that already serves more than the limit keeps its own size.
        assertEquals(60, RecipeDetailHelper.servingsForMultiplier(60, 1));
        assertEquals(60, RecipeDetailHelper.servingsForMultiplier(60, 2));
        assertEquals(30, RecipeDetailHelper.servingsForMultiplier(60, 0.5));
    }

    @Test
    public void selectedPortionIndex_followsTheServingsShown() {
        assertEquals(0, RecipeDetailHelper.selectedPortionIndex(4, 2));
        assertEquals(1, RecipeDetailHelper.selectedPortionIndex(4, 4));
        assertEquals(2, RecipeDetailHelper.selectedPortionIndex(4, 8));
        assertEquals(3, RecipeDetailHelper.selectedPortionIndex(4, 12));
        assertEquals(-1, RecipeDetailHelper.selectedPortionIndex(4, 5));
        assertEquals(0, RecipeDetailHelper.selectedPortionIndex(3, 2));
        assertEquals(3, RecipeDetailHelper.selectedPortionIndex(20, 50));
        // Several chips give the same servings here: the original size, or the smaller chip, is shown.
        assertEquals(1, RecipeDetailHelper.selectedPortionIndex(1, 1));
        assertEquals(1, RecipeDetailHelper.selectedPortionIndex(50, 50));
        assertEquals(2, RecipeDetailHelper.selectedPortionIndex(25, 50));
    }

    @Test
    public void displayValues_fallBackWhenUnset() {
        RecipeEntity recipe = new RecipeEntity("Poha", "Mom", "Breakfast", "");
        assertEquals(RecipeDetailHelper.FALLBACK_TOTAL_MINUTES,
                RecipeDetailHelper.displayTotalMinutes(recipe));
        assertEquals("Easy", RecipeDetailHelper.difficultyOrDefault(recipe));
        recipe.setDifficulty("  ");
        assertEquals("Easy", RecipeDetailHelper.difficultyOrDefault(recipe));
        recipe.setDifficulty("Hard");
        assertEquals("Hard", RecipeDetailHelper.difficultyOrDefault(recipe));
        recipe.setPrepTimeMinutes(5);
        recipe.setCookTimeMinutes(10);
        assertEquals(15, RecipeDetailHelper.totalTimeMinutes(recipe));
        assertEquals(15, RecipeDetailHelper.displayTotalMinutes(recipe));
    }

    @Test
    public void joinHelpers_matchDetailSeparators() {
        assertEquals("Prep 10  \u2022  Cook 25  \u2022  Serves 4",
                RecipeDetailHelper.joinMetaParts(Arrays.asList("Prep 10", "Cook 25", "Serves 4")));
        assertEquals("Serves 4",
                RecipeDetailHelper.joinMetaParts(Collections.singletonList("Serves 4")));
        assertEquals("300 kcal   12 g protein",
                RecipeDetailHelper.joinNutritionParts(Arrays.asList("300 kcal", "12 g protein")));
        assertEquals("", RecipeDetailHelper.joinNutritionParts(Collections.emptyList()));
    }

    @Test
    public void hasText_rejectsNullAndBlank() {
        assertFalse(RecipeDetailHelper.hasText(null));
        assertFalse(RecipeDetailHelper.hasText("   "));
        assertTrue(RecipeDetailHelper.hasText(" dal "));
    }

    @Test
    public void buildPlainTextShare_assemblesAllSections() {
        RecipeDetailHelper.ShareLabels labels = new RecipeDetailHelper.ShareLabels(
                "Chef: Mom", "Video / Link", "Ingredients", "Instructions", "Occasion: Diwali",
                "Secret tip", "Notes", "Shared from Annapurna");
        String text = RecipeDetailHelper.buildPlainTextShare(
                fullRecipe(), labels, Arrays.asList("1 cup dal", "2 tomatoes"), true);

        assertEquals("*Dal Tadka*\n"
                + "Chef: Mom\n\n"
                + "Video / Link: https://example.com/dal\n\n"
                + "*Ingredients:*\n"
                + "- 1 cup dal\n"
                + "- 2 tomatoes\n"
                + "\n"
                + "*Instructions:*\n"
                + "Boil.\nTemper.\n\n"
                + "Occasion: Diwali\n\n"
                + "Secret tip: Ghee last\n\n"
                + "Notes: Soak overnight\n\n"
                + "Shared from Annapurna", text);
    }

    @Test
    public void buildPlainTextShare_usesLocalizedVideoLinkLabel() {
        RecipeDetailHelper.ShareLabels labels = new RecipeDetailHelper.ShareLabels(
                "शेफ: Mom", "वीडियो / लिंक", "सामग्री सूची", "बनाने की विधि", null,
                "मम्मी का सीक्रेट नुस्खा", "अतिरिक्त नोट्स", "Footer");

        String text = RecipeDetailHelper.buildPlainTextShare(
                fullRecipe(), labels, Collections.emptyList(), true);

        assertTrue(text.contains("शेफ: Mom\n\nवीडियो / लिंक: https://example.com/dal\n\n"));
        assertFalse(text.contains("Video / Link"));
    }

    @Test
    public void buildPlainTextShare_omitsEmptySections() {
        RecipeEntity recipe = new RecipeEntity("Poha", "Mom", "Breakfast", "");
        RecipeDetailHelper.ShareLabels labels = new RecipeDetailHelper.ShareLabels(
                "Chef: Mom", "Video / Link", "Ingredients", "Instructions", null,
                "Secret tip", "Notes", "Footer");
        String text = RecipeDetailHelper.buildPlainTextShare(
                recipe, labels, Collections.emptyList(), true);
        assertEquals("*Poha*\nChef: Mom\n\nFooter", text);
    }

    @Test
    public void buildPlainTextShare_omitsSourceLinkWhenDisabled() {
        RecipeDetailHelper.ShareLabels labels = new RecipeDetailHelper.ShareLabels(
                "Chef: Mom", "Video / Link", "Ingredients", "Instructions", null,
                "Secret tip", "Notes", "Footer");

        String text = RecipeDetailHelper.buildPlainTextShare(
                fullRecipe(), labels, Collections.emptyList(), false);

        assertFalse(text.contains("Video / Link:"));
        assertFalse(text.contains("https://example.com/dal"));
        assertTrue(text.contains("*Dal Tadka*"));
        assertTrue(text.contains("*Instructions:*"));
        assertTrue(text.contains("Boil.\nTemper."));
        assertTrue(text.contains("Secret tip: Ghee last"));
        assertTrue(text.contains("Notes: Soak overnight"));
        assertTrue(text.endsWith("Footer"));
    }

    @Test
    public void buildPlainTextShare_omitsSourceLinkWhenUnavailable() {
        RecipeEntity recipe = new RecipeEntity("Poha", "Mom", "Breakfast", "");
        RecipeDetailHelper.ShareLabels labels = new RecipeDetailHelper.ShareLabels(
                "Chef: Mom", "Video / Link", "Ingredients", "Instructions", null,
                "Secret tip", "Notes", "Footer");

        String text = RecipeDetailHelper.buildPlainTextShare(
                recipe, labels, Collections.emptyList(), true);

        assertFalse(text.contains("Video / Link:"));
        assertEquals("*Poha*\nChef: Mom\n\nFooter", text);
    }

    @Test
    public void buildPlainTextShare_omitsLocalMediaUrisWhenEnabled() {
        RecipeEntity recipe = new RecipeEntity(
                "Local Video Recipe", "Mom", "Breakfast",
                "content://com.example.provider/video/123");
        RecipeDetailHelper.ShareLabels labels = new RecipeDetailHelper.ShareLabels(
                "Chef: Mom", "Video / Link", "Ingredients", "Instructions", null,
                "Secret tip", "Notes", "Footer");

        String contentUriText = RecipeDetailHelper.buildPlainTextShare(
                recipe, labels, Collections.emptyList(), true);
        assertFalse(contentUriText.contains("Video / Link:"));
        assertFalse(contentUriText.contains("content://"));

        recipe.setVideoPath("file:///storage/emulated/0/Movies/recipe.mp4");
        String fileUriText = RecipeDetailHelper.buildPlainTextShare(
                recipe, labels, Collections.emptyList(), true);
        assertFalse(fileUriText.contains("Video / Link:"));
        assertFalse(fileUriText.contains("file://"));
    }

    @Test
    public void scaledIngredientLines_scalesEachParsedLine() {
        assertEquals(Arrays.asList("2 cup dal", "4 tomatoes"),
                RecipeDetailHelper.scaledIngredientLines("1 cup dal\n2 tomatoes", 2, 4, false));
        assertTrue(RecipeDetailHelper.scaledIngredientLines(null, 2, 4, false).isEmpty());
        assertTrue(RecipeDetailHelper.scaledIngredientLines("  ", 2, 4, false).isEmpty());
    }

    @Test
    public void groceryPlanning_classifiesAndDeduplicates() {
        GroceryItemEntity onList = new GroceryItemEntity(" Milk ", "Manual");
        GroceryItemEntity bought = new GroceryItemEntity("Eggs", "Manual");
        bought.setPurchased(true);
        Set<String> keys = RecipeDetailHelper.unpurchasedGroceryKeys(Arrays.asList(onList, bought));
        assertEquals(Collections.singleton("milk"), keys);
        assertTrue(RecipeDetailHelper.unpurchasedGroceryKeys(null).isEmpty());

        List<PantryItemEntity> pantry = Collections.singletonList(
                new PantryItemEntity("rice", "In Stock"));
        List<RecipeDetailHelper.GroceryCandidateState> states =
                RecipeDetailHelper.classifyGroceryCandidates(
                        Arrays.asList("milk", "2 cups rice", "paneer"), keys, pantry);
        assertEquals(Arrays.asList(
                RecipeDetailHelper.GroceryCandidateState.ON_LIST,
                RecipeDetailHelper.GroceryCandidateState.IN_PANTRY,
                RecipeDetailHelper.GroceryCandidateState.NEW), states);

    }

    @Test
    public void testExtractStepTimerMinutes() {
        assertEquals(15, RecipeDetailHelper.extractStepTimerMinutes("Simmer covered for 15 minutes."));
        assertEquals(45, RecipeDetailHelper.extractStepTimerMinutes("Bake at 180C for 45 mins."));
        assertEquals(120, RecipeDetailHelper.extractStepTimerMinutes("Marinate in fridge for 2 hours."));
        assertEquals(0, RecipeDetailHelper.extractStepTimerMinutes("Garnish with chopped cilantro and serve."));
        assertEquals(0, RecipeDetailHelper.extractStepTimerMinutes(null));
    }

    @Test
    public void testCalculateMacroPercentages() {
        int[] macros = RecipeDetailHelper.calculateMacroPercentages(20f, 40f, 10f);
        assertEquals(24, macros[0]);
        assertEquals(48, macros[1]);
        assertEquals(28, macros[2]);
        assertArrayEquals(new int[]{0, 0, 0}, RecipeDetailHelper.calculateMacroPercentages(0f, 0f, 0f));
    }

    @Test
    public void readingTime_handlesEmptyShortAndLongText() {
        assertEquals(0, RecipeDetailHelper.calculateEstimatedReadingTimeSeconds(null));
        assertEquals(0, RecipeDetailHelper.calculateEstimatedReadingTimeSeconds("   "));
        assertEquals(1, RecipeDetailHelper.calculateEstimatedReadingTimeSeconds("Boil"));
        assertEquals(1, RecipeDetailHelper.calculateEstimatedReadingTimeSeconds("  Boil   the\nrice  "));
        assertEquals(60, RecipeDetailHelper.calculateEstimatedReadingTimeSeconds(
                String.join(" ", Collections.nCopies(200, "word"))));
    }

    @Test
    public void calculateTotalTimeMinutes_formatsMinutesHoursAndZero() {
        assertEquals("0 mins", RecipeDetailHelper.calculateTotalTimeMinutes(0, 0));
        assertEquals("45 mins", RecipeDetailHelper.calculateTotalTimeMinutes(15, 30));
        assertEquals("1 hr", RecipeDetailHelper.calculateTotalTimeMinutes(20, 40));
        assertEquals("1 hr 15 mins", RecipeDetailHelper.calculateTotalTimeMinutes(30, 45));
        assertEquals("2 hr 5 mins", RecipeDetailHelper.calculateTotalTimeMinutes(65, 60));
        assertEquals("10 mins", RecipeDetailHelper.calculateTotalTimeMinutes(-5, 10));
    }

    @Test
    public void testTotalTimeOverflowSaturates() {
        RecipeEntity recipe = new RecipeEntity();
        recipe.setPrepTimeMinutes(Integer.MAX_VALUE);
        recipe.setCookTimeMinutes(Integer.MAX_VALUE);
        assertEquals(20160, RecipeDetailHelper.totalTimeMinutes(recipe)); // prep+cook each bounded to 10080
        assertEquals(20160, RecipeDetailHelper.displayTotalMinutes(recipe));
        assertFalse(RecipeDetailHelper.calculateTotalTimeMinutes(
                Integer.MAX_VALUE, Integer.MAX_VALUE).startsWith("-"));
    }
}
