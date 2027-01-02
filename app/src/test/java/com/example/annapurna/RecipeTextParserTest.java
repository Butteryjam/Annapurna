// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class RecipeTextParserTest {

    @Test
    public void parsesStandardEnglishRecipeAndPreservesUnrecognizedText() {
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(
                "Tomato Rice\n\nIngredients:\n2 cups rice\n1 tomato\n\nInstructions:\n"
                        + "Rinse the rice.\nCook until tender.\nSource: family chat");

        assertEquals("Tomato Rice", parsed.getTitle());
        assertEquals(Arrays.asList("2 cups rice", "1 tomato"), parsed.getIngredients());
        assertEquals(Arrays.asList("Rinse the rice.", "Cook until tender."), parsed.getInstructions());
        assertEquals(Collections.singletonList("Source: family chat"), parsed.getLeftovers());
    }

    @Test
    public void parsesNumberedCookingSteps() {
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(
                "Tea\nIngredients\n1 cup water\n2 tsp tea\nDirections\n1. Boil water.\n2) Add tea and simmer.");

        assertEquals(Arrays.asList("Boil water.", "Add tea and simmer."), parsed.getInstructions());
        assertEquals(Arrays.asList("1 cup water", "2 tsp tea"), parsed.getIngredients());
    }

    @Test
    public void parsesBulletedIngredientsWithCommonMarkers() {
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(
                "Salad\nIngredient List:\n- 1 cucumber\n* 2 tomatoes\n• salt to taste\nMethod:\nMix and serve.");

        assertEquals(Arrays.asList("1 cucumber", "2 tomatoes", "salt to taste"), parsed.getIngredients());
        assertEquals(Collections.singletonList("Mix and serve."), parsed.getInstructions());
    }

    @Test
    public void infersSectionsFromUnheadedQuantityAndActionLines() {
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(
                "Masala Omelette\n2 eggs\n1 onion\nWhisk the eggs.\nCook in a hot pan.");

        assertEquals("Masala Omelette", parsed.getTitle());
        assertEquals(Arrays.asList("2 eggs", "1 onion"), parsed.getIngredients());
        assertEquals(Arrays.asList("Whisk the eggs.", "Cook in a hot pan."), parsed.getInstructions());
        assertTrue(parsed.getLeftovers().isEmpty());
    }

    @Test
    public void parsesHindiAndEnglishMixedHeadings() {
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(
                "दाल\nसामग्री / Ingredients:\n1 कप दाल\nनमक\nविधि / Instructions:\n"
                        + "दाल धो लें।\nपानी डालकर पकाएं।");

        assertEquals("दाल", parsed.getTitle());
        assertEquals(Arrays.asList("1 कप दाल", "नमक"), parsed.getIngredients());
        assertEquals(Arrays.asList("दाल धो लें।", "पानी डालकर पकाएं।"), parsed.getInstructions());
    }

    @Test
    public void emptyAndNullInputReturnEmptyResult() {
        assertTrue(RecipeTextParser.parse("").isEmpty());
        assertTrue(RecipeTextParser.parse(" \n\r\n ").isEmpty());
        assertTrue(RecipeTextParser.parse(null).isEmpty());
    }

    @Test
    public void extractsInlineTitleAndInlineHeadingContent() {
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(
                "Recipe: Quick Dal\nIngredients: 1 cup lentils\nInstructions - Boil until soft.");

        assertEquals("Quick Dal", parsed.getTitle());
        assertEquals(Collections.singletonList("1 cup lentils"), parsed.getIngredients());
        assertEquals(Collections.singletonList("Boil until soft."), parsed.getInstructions());
    }

    @Test
    public void blankLinesDoNotBreakSectionsOrCreateEmptyItems() {
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(
                "Rice\n\nWhat You'll Need\n\n1 cup rice\n\nSteps\n\nRinse.\n\nCook.");

        assertEquals(Collections.singletonList("1 cup rice"), parsed.getIngredients());
        assertEquals(Arrays.asList("Rinse.", "Cook."), parsed.getInstructions());
    }

    @Test
    public void missingTitleKeepsClassifiedRecipeContent() {
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(
                "Ingredients:\n2 potatoes\nMethod:\nBoil until soft.");

        assertEquals("", parsed.getTitle());
        assertEquals(Collections.singletonList("2 potatoes"), parsed.getIngredients());
        assertEquals(Collections.singletonList("Boil until soft."), parsed.getInstructions());
    }

    @Test
    public void duplicateKnownHeadingsContinueCollectingItems() {
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(
                "Quick Soup\nIngredients:\n2 carrots\nIngredients:\n1 onion\n"
                        + "Method:\nBoil vegetables.\nMethod:\nBlend until smooth.");

        assertEquals(Arrays.asList("2 carrots", "1 onion"), parsed.getIngredients());
        assertEquals(Arrays.asList("Boil vegetables.", "Blend until smooth."), parsed.getInstructions());
        assertTrue(parsed.getLeftovers().isEmpty());
    }

    @Test
    public void unknownHeadingsAndLinesRemainInLeftovers() {
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(
                "Soup\nIngredients:\n2 carrots\nGarnish ideas:\nparsley and lemon\nInstructions:\nSimmer.");

        assertEquals(Arrays.asList("Garnish ideas:", "parsley and lemon"), parsed.getLeftovers());
        assertEquals(Collections.singletonList("2 carrots"), parsed.getIngredients());
        assertEquals(Collections.singletonList("Simmer."), parsed.getInstructions());
    }

    @Test
    public void supportsNumberingWithoutWhitespaceAndUnusualNumberStyles() {
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(
                "Method\n01) Heat oil.\n2. Add spices.\n3 Stir well.");

        assertEquals(Arrays.asList("Heat oil.", "Add spices.", "Stir well."), parsed.getInstructions());
    }

    @Test
    public void recognizesIngredientsAndInstructionsWhenTheirHeadingsAreReversed() {
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(
                "Method\nMix the batter.\nCook on a griddle.\nIngredients\n2 cups flour\n1 cup water");

        assertEquals(Arrays.asList("Mix the batter.", "Cook on a griddle."), parsed.getInstructions());
        assertEquals(Arrays.asList("2 cups flour", "1 cup water"), parsed.getIngredients());
    }

    @Test
    public void preservesUnclassifiedLinesAndDoesNotCrashOnMalformedText() {
        String odd = "\uFEFFRecipe name: \n### Strange heading\n@@@\n";
        RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(odd);

        assertEquals("@@@", parsed.getTitle());
        assertEquals(Collections.singletonList("### Strange heading"), parsed.getLeftovers());
        assertFalse(parsed.isEmpty());
    }
}
