// SPDX-License-Identifier: MIT
package com.example.annapurna;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class SampleRecipeSeederTest {

    @Test
    public void createStarterRecipes_returns58AuthenticRecipesWithoutKandaBatata() {
        List<RecipeEntity> recipes = SampleRecipeSeeder.createStarterRecipes();
        assertEquals(58, recipes.size());

        Set<String> seenNames = new HashSet<>();
        int nonVegCount = 0;
        int eggCount = 0;
        int fishOrSeafoodCount = 0;
        int vegCount = 0;
        int beverageCount = 0;

        for (RecipeEntity recipe : recipes) {
            String lowerName = recipe.getName().toLowerCase(Locale.ROOT);
            assertFalse("Kanda Batata must be removed", lowerName.contains("kanda batata"));
            assertTrue("Duplicate starter recipe: " + recipe.getName(), seenNames.add(lowerName));

            String tags = recipe.getDietaryTags() != null
                    ? recipe.getDietaryTags().toLowerCase(Locale.ROOT)
                    : "";
            if ("Beverages".equals(recipe.getCategory())) {
                beverageCount++;
            } else if (tags.contains("non vegetarian")) {
                nonVegCount++;
                if (tags.contains("egg")) eggCount++;
                if (tags.contains("fish") || tags.contains("seafood")) fishOrSeafoodCount++;
            } else {
                vegCount++;
            }
        }

        assertTrue("Expected at least 25 veg dishes, got " + vegCount, vegCount >= 25);
        assertTrue("Expected at least 15 non-veg/egg dishes, got " + nonVegCount, nonVegCount >= 15);
        assertTrue("Expected egg dishes in starters", eggCount >= 4);
        assertTrue("Expected fish/seafood dishes in starters", fishOrSeafoodCount >= 3);
        assertTrue("Expected at least 8 beverages, got " + beverageCount, beverageCount >= 8);
    }

    @Test
    public void createStarterRecipes_containsCompleteNutritionImagesAndMetadata() {
        List<RecipeEntity> recipes = SampleRecipeSeeder.createStarterRecipes();

        for (RecipeEntity recipe : recipes) {
            String label = recipe.getName();
            assertNotNull(label);
            assertFalse(label.trim().isEmpty());
            assertFalse("Missing chef for " + label, recipe.getChef().trim().isEmpty());
            assertFalse("Missing category for " + label, recipe.getCategory().trim().isEmpty());
            assertFalse("Missing ingredients for " + label, recipe.getIngredients().trim().isEmpty());
            assertFalse("Missing instructions for " + label, recipe.getInstructions().trim().isEmpty());
            assertFalse("Missing calories for " + label, recipe.getCalories().trim().isEmpty());
            assertFalse("Missing protein for " + label, recipe.getProtein().trim().isEmpty());
            assertFalse("Missing carbs for " + label, recipe.getCarbs().trim().isEmpty());
            assertFalse("Missing fats for " + label, recipe.getFats().trim().isEmpty());
            assertFalse("Missing fiber for " + label, recipe.getFiber().trim().isEmpty());
            assertFalse("Missing sugar for " + label, recipe.getSugar().trim().isEmpty());
            assertFalse("Missing sodium for " + label, recipe.getSodium().trim().isEmpty());
            assertFalse("Missing saturatedFat for " + label, recipe.getSaturatedFat().trim().isEmpty());
            assertFalse("Missing servingWeightGrams for " + label, recipe.getServingWeightGrams().trim().isEmpty());
            assertEquals("ifct_curated", recipe.getNutritionSource());
            assertFalse("Missing cookware for " + label, recipe.getCookware().trim().isEmpty());
            assertFalse("Missing dietaryTags for " + label, recipe.getDietaryTags().trim().isEmpty());
            assertFalse("Missing yieldText for " + label, recipe.getYieldText().trim().isEmpty());
            assertTrue("Servings must be positive for " + label, recipe.getServings() > 0);
            assertTrue("Missing bundled photo URI for " + label,
                    recipe.getThumbnailUrl() != null && recipe.getThumbnailUrl().startsWith(SampleRecipeImages.URI_PREFIX));
            assertTrue("Unresolved drawable for " + label + " (" + recipe.getThumbnailUrl() + ")",
                    SampleRecipeImages.resolveResId(recipe.getThumbnailUrl()) != 0);
        }
    }

    private static boolean hasDevanagari(String text) {
        if (text == null) return false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 'ऀ' && c <= 'ॿ') return true;
        }
        return false;
    }

    private static int lineCount(String text) {
        return text == null || text.isEmpty() ? 0 : text.split("\n", -1).length;
    }

    @Test
    public void hindiStartersHaveFullHindiBodiesAndLocalizedStructuredFields() {
        List<RecipeEntity> english = SampleRecipeSeeder.createStarterRecipes("en");
        List<RecipeEntity> hindi = SampleRecipeSeeder.createStarterRecipes("hi");
        assertEquals(58, hindi.size());
        java.util.Set<String> occasions = new HashSet<>();
        for (int i = 0; i < hindi.size(); i++) {
            RecipeEntity en = english.get(i);
            RecipeEntity hi = hindi.get(i);
            String label = en.getName();
            assertTrue("Hindi ingredients for " + label, hasDevanagari(hi.getIngredients()));
            assertTrue("Hindi instructions for " + label, hasDevanagari(hi.getInstructions()));
            assertTrue("Hindi secret tip for " + label, hasDevanagari(hi.getSecretTip()));
            assertTrue("Hindi cooking notes for " + label, hasDevanagari(hi.getCookingNotes()));
            assertEquals("Ingredient line count for " + label,
                    lineCount(en.getIngredients()), lineCount(hi.getIngredients()));
            assertEquals("Instruction line count for " + label,
                    lineCount(en.getInstructions()), lineCount(hi.getInstructions()));
            assertTrue("Hindi cookware for " + label, hasDevanagari(hi.getCookware()));
            assertTrue("Hindi dietary tags for " + label, hasDevanagari(hi.getDietaryTags()));
            assertTrue("Hindi yield for " + label, hasDevanagari(hi.getYieldText()));
            assertTrue("Hindi occasion for " + label, hasDevanagari(hi.getOccasion()));
            occasions.add(hi.getOccasion());
            assertEquals("hi", hi.getSourceLanguage());
            assertEquals(en.getCategory(), hi.getCategory());
            assertEquals(en.getDifficulty(), hi.getDifficulty());
            assertEquals(en.getName(), hi.getOriginalName());
            assertEquals(SampleRecipeSeeder.sampleKeyFor(en),
                    SampleRecipeSeeder.sampleKeyFor(hi));
            // Leading quantity and unit tokens survive for the scaler.
            String[] enLines = en.getIngredients().split("\n", -1);
            String[] hiLines = hi.getIngredients().split("\n", -1);
            for (int j = 0; j < enLines.length; j++) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("^(\\d+(?:\\.\\d+)?(?:/\\d+)?)\\s+(cup|cups|tbsp|tsp|g|cloves|pinch|sprig|inch)\\b")
                        .matcher(enLines[j]);
                if (m.find()) {
                    assertTrue("Unit token kept for " + label + ": " + enLines[j],
                            hiLines[j].startsWith(m.group(1) + " " + m.group(2)));
                    String scaled = RecipeScalerUtil.scaleIngredientLine(hiLines[j], 2, 4);
                    assertFalse("Hindi line scales for " + label + ": " + hiLines[j],
                            scaled.equals(hiLines[j]));
                }
            }
        }
        assertTrue("Occasions are per recipe, not one generic string: " + occasions.size(),
                occasions.size() > 40);
    }

    @Test
    public void filterNewStartersPreventsDuplicatesAcrossLanguageSwitch() {
        List<RecipeEntity> english = SampleRecipeSeeder.createStarterRecipes("en");
        List<RecipeEntity> hindi = SampleRecipeSeeder.createStarterRecipes("hi");
        assertTrue(SampleRecipeSeeder.filterNewStarters(english, hindi).isEmpty());
        assertTrue(SampleRecipeSeeder.filterNewStarters(hindi, english).isEmpty());
        assertEquals(58, SampleRecipeSeeder.filterNewStarters(
                java.util.Collections.emptyList(), hindi).size());
        // Legacy rows seeded before originalName existed on English starters.
        List<RecipeEntity> legacy = SampleRecipeSeeder.createStarterRecipes("en");
        for (RecipeEntity recipe : legacy) recipe.setOriginalName(null);
        assertTrue(SampleRecipeSeeder.filterNewStarters(legacy,
                SampleRecipeSeeder.createStarterRecipes("hi")).isEmpty());
    }

    @Test
    public void hindiAndMarathiStartersStayLocalizedWithCanonicalCategories() {
        String[] langs = {"hi", "mr", "gu", "ta", "bn"};
        List<RecipeEntity> english = SampleRecipeSeeder.createStarterRecipes("en");
        for (String lang : langs) {
            List<RecipeEntity> localized = SampleRecipeSeeder.createStarterRecipes(lang);
            assertEquals("Expected 58 starters for " + lang, 58, localized.size());
            for (int i = 0; i < localized.size(); i++) {
                assertEquals(english.get(i).getCategory(), localized.get(i).getCategory());
                assertEquals(english.get(i).getDifficulty(), localized.get(i).getDifficulty());
                assertEquals(english.get(i).getThumbnailUrl(), localized.get(i).getThumbnailUrl());
                assertFalse(localized.get(i).getName().trim().isEmpty());
            }
        }
    }

    @Test
    public void relocalizeExistingStartersUpdatesUntouchedEnglishRowsOnly() {
        List<RecipeEntity> english = SampleRecipeSeeder.createStarterRecipes("en");
        RecipeEntity untouched = english.get(0);
        untouched.setId(41);
        untouched.setFavorite(true);
        RecipeEntity edited = english.get(1);
        edited.setId(42);
        edited.setIngredients("my own edited ingredients");

        List<RecipeEntity> updated = SampleRecipeSeeder.relocalizeExistingStarters(
                java.util.Arrays.asList(untouched, edited),
                SampleRecipeSeeder.createStarterRecipes("hi"));

        assertEquals(1, updated.size());
        assertEquals(41, updated.get(0).getId());
        assertTrue(updated.get(0).isFavorite());
        assertFalse(updated.get(0).getIngredients().equals(untouched.getIngredients()));
    }
}
