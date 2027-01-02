// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LinkAndParserUpgradesTest {

    @Test
    public void supportsPinterestIndiaNewPlatformsAndTrackingCleanup() {
        assertEquals("https://www.pinterest.com/pin/1234567890/",
                LinkParserUtil.normalizeWebUrl("https://www.pinterest.in/pin/1234567890/?epik=abc&invite_code=xyz"));
        assertEquals(LinkParserUtil.SOURCE_REDDIT,
                LinkParserUtil.detectSource("https://old.reddit.com/r/recipes/comments/abc/dal/"));
        assertEquals(LinkParserUtil.SOURCE_SUBSTACK,
                LinkParserUtil.detectSource("https://chef.substack.com/p/paneer-tikka"));
        assertEquals(LinkParserUtil.SOURCE_THREADS,
                LinkParserUtil.detectSource("https://www.threads.net/@chef/post/123"));
        assertEquals(LinkParserUtil.SOURCE_VIMEO,
                LinkParserUtil.detectSource("https://vimeo.com/123456789"));
        assertEquals(LinkParserUtil.SOURCE_DAILYMOTION,
                LinkParserUtil.detectSource("https://www.dailymotion.com/video/x8abc"));

        String cleaned = LinkParserUtil.normalizeWebUrl(
                "https://example.com/recipe?id=42&ab_channel=test&pp=xyz&start_radio=1&share_url=foo");
        assertEquals("https://example.com/recipe?id=42", cleaned);
    }

    @Test
    public void extractsAllUrlsAndYouTubeTimestamps() {
        String msg = "Channel https://example.com/profile and recipe https://example.com/paneer here!";
        List<String> urls = LinkParserUtil.extractAllUrls(msg);
        assertEquals(2, urls.size());
        assertEquals("https://example.com/paneer", urls.get(1));
        assertEquals(130, LinkParserUtil.extractYouTubeTimestampSeconds(
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=2m10s"));
    }

    @Test
    public void sharedTextWithoutLinksHasNoChoices() {
        assertEquals(List.of(), LinkParserUtil.extractAllUrls("Try this recipe tonight"));
    }

    @Test
    public void oneSharedSocialLinkIsReturnedOnlyOnce() {
        String recipe = "https://youtu.be/dQw4w9WgXcQ";
        assertEquals(List.of(recipe), LinkParserUtil.extractAllUrls("Recipe: " + recipe));
    }

    @Test
    public void mixedSharedLinksAreKeptInTextOrder() {
        String profile = "https://example.com/profile";
        String recipe = "https://youtu.be/dQw4w9WgXcQ";
        String bareRecipe = "youtu.be/dQw4w9WgXcQ";
        assertEquals(List.of(profile, recipe),
                LinkParserUtil.extractAllUrls("Profile " + profile + " Recipe (" + bareRecipe + ")."));
        assertEquals(List.of(recipe, profile),
                LinkParserUtil.extractAllUrls("Recipe " + bareRecipe, "Profile " + profile, recipe));
    }

    @Test
    public void videoDescriptionKeepsCaloriesAndJsonLdExtractsMicronutrients() {
        WebRecipeParserUtil.ParsedWebRecipe video = new WebRecipeParserUtil.ParsedWebRecipe();
        WebRecipeParserUtil.extractRecipeFromVideoDescription(
                "Ingredients:\n200g paneer\n1 cup curd\nCalories: 320 kcal\nProtein: 22g\nCarbs: 14g\nFat: 18g",
                video);
        assertEquals("320", video.calories);
        assertEquals("22", video.protein);
        assertEquals("14", video.carbs);
        assertEquals("18", video.fats);

        String jsonLdHtml = "<html><head><script type=\"application/ld+json\">{"
                + "\"@type\":\"Recipe\",\"name\":\"Dal Tadka\",\"suitableForDiet\":\"https://schema.org/VegetarianDiet\","
                + "\"recipeYield\":\"4 servings\","
                + "\"nutrition\":{\"calories\":\"280 kcal\",\"proteinContent\":\"14 g\","
                + "\"carbohydrateContent\":\"40 g\",\"fatContent\":\"7 g\","
                + "\"fiberContent\":\"9 g\",\"sugarContent\":\"3 g\",\"sodiumContent\":\"480 mg\","
                + "\"saturatedFatContent\":\"2 g\",\"servingSize\":\"250 g\"}}"
                + "</script></head><body></body></html>";
        WebRecipeParserUtil.ParsedWebRecipe web = WebRecipeParserUtil.parseHtml(jsonLdHtml);
        assertEquals("9", web.fiber);
        assertEquals("3", web.sugar);
        assertEquals("480", web.sodium);
        assertEquals("2", web.saturatedFat);
        assertEquals("json_ld", web.nutritionSource);
        assertEquals("Vegetarian", web.dietaryTags);
    }

    @Test
    public void translationPreservesQuantitiesAndDetectsHinglish() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = new WebRecipeParserUtil.ParsedWebRecipe();
        parsed.name = "Paneer Bhurji";
        parsed.ingredients = "1/2 cup dahi\n2 tbsp ghee\n1 tsp haldi namak jeera dhaniya";
        ImportTranslationUtil.Translator fake = new ImportTranslationUtil.Translator() {
            @Override public String identifyLanguage(String sample) { return "en"; }
            @Override public String translate(String text, String src, String dst) {
                return text.replace("dahi", "curd").replace("ghee", "clarified butter");
            }
        };
        assertTrue(ImportTranslationUtil.looksLikeHinglish(parsed.ingredients));
        ImportTranslationUtil.translateIfNeeded(parsed, true, fake, "Original (%1$s):", "en", 5000L);
        assertTrue(parsed.ingredients.contains("1/2 cup"));
        assertTrue(parsed.ingredients.contains("2 tbsp"));
        assertTrue(parsed.ingredients.contains("curd"));
    }

    @Test
    public void recipeScalerIncludesIndianUnitsAndExportProvenance() {
        RecipeEntity recipe = new RecipeEntity("Dal Tadka", "Mom", "Main Course", "");
        recipe.setCalories("280");
        recipe.setProtein("14");
        recipe.setFiber("9");
        recipe.setNutritionSource("offline_estimate");
        String md = RecipeScalerUtil.formatRecipeMarkdown(recipe, 2, false);
        assertTrue(md.contains("Fiber: 9g"));
        assertTrue(md.contains("offline estimate"));
        assertEquals("1/2 cup curd", RecipeScalerUtil.replaceVulgarFractions("½ cup curd"));
    }
}
