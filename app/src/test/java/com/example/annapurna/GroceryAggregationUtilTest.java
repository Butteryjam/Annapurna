// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class GroceryAggregationUtilTest {

    @Test
    public void combinesMatchingIngredientsFromTwoRecipes() {
        List<String> ingredients = new ArrayList<>(
                RecipeScalerUtil.parseIngredientLines("1 cup Milk\n2 Eggs"));
        ingredients.addAll(RecipeScalerUtil.parseIngredientLines("2 cups milk\n1 egg"));

        assertEquals(Arrays.asList("3 cups Milk", "3 Eggs"),
                GroceryAggregationUtil.aggregateIngredients(ingredients));
    }

    @Test
    public void addsFractionsAndUnicodeMixedAmounts() {
        assertEquals(Arrays.asList("2.75 cups Milk", "2 cups Cream"),
                GroceryAggregationUtil.aggregateIngredients(Arrays.asList(
                        "1/4 cup Milk", "1½ cups milk", "1 ¼ cups Cream",
                        "1 cup Milk", "½ cup Cream", "¼ cup Cream")));
    }

    @Test
    public void roundsOnceAfterSummingAllFractions() {
        assertEquals(Collections.singletonList("1 cup Milk"),
                GroceryAggregationUtil.aggregateIngredients(
                        Collections.nCopies(7, "1/7 cup Milk")));
    }

    @Test
    public void keepsSmallTotalsAndSubunitConversions() {
        assertEquals(Arrays.asList("0.002 cups Milk", "1.001 kg Flour", "1.001 l Stock"),
                GroceryAggregationUtil.aggregateIngredients(Arrays.asList(
                        "1/1000 cup Milk", "1/1000 cup Milk", "1 kg Flour", "1 g Flour",
                        "1 l Stock", "1 ml Stock")));
    }

    @Test
    public void distinguishesNamesThatDifferByVowelMarks() {
        assertEquals(Arrays.asList("3 cups दाल", "2 cups दिल", "3 Café"),
                GroceryAggregationUtil.aggregateIngredients(Arrays.asList(
                        "1 cup दाल", "2 cups दिल", "2 cups दाल", "1 Café", "2 Cafe\u0301")));
    }

    @Test
    public void supportsSpacedFractionsAndPreservesTrailingRanges() {
        assertEquals(Arrays.asList("1 cup Milk", "Rice 1 to 2 cups", "Rice 1 to 2 cups",
                        "Stock 1 – 2 l", "Stock 1 – 2 l", "1 / tsp Salt", "1 / tsp Salt"),
                GroceryAggregationUtil.aggregateIngredients(Arrays.asList(
                        "1 / 2 cup Milk", "1/2 cup Milk", "Rice 1 to 2 cups", "Rice 1 to 2 cups",
                        "Stock 1 – 2 l", "Stock 1 – 2 l", "1 / tsp Salt", "1 / tsp Salt")));
    }

    @Test
    public void groceryQuantityLabelsDoNotOverflowWhenFormatted() {
        assertEquals("3000000000 cup",
                GroceryMergeAndAisleHelper.mergeQuantityLabels("1500000000 cups", "1500000000 cups"));
        assertEquals("20000000000000000000",
                GroceryMergeAndAisleHelper.mergeQuantityLabels("10000000000000000000", "10000000000000000000"));
    }

    @Test
    public void preservesBothLinesWhenTheirSumIsTooLarge() {
        String line = "9" + "0".repeat(307) + " Eggs";
        assertEquals(Arrays.asList(line, line),
                GroceryAggregationUtil.aggregateIngredients(Arrays.asList(line, line)));
    }

    @Test
    public void convertsCompatibleUnitsAndKeepsOtherGroupsInFirstSeenOrder() {
        assertEquals(Arrays.asList("1.5 kg Flour", "2 Eggs", "2 cups flour", "1.25 l Stock"),
                GroceryAggregationUtil.aggregateIngredients(Arrays.asList(
                        "500g Flour", "2 Eggs", "1 cup flour", "Stock (250ml)",
                        "1 kg flour", "16 tbsp Flour", "1l Stock")));
    }

    @Test
    public void preservesQualitativeMalformedAndMissingAmounts() {
        assertEquals(Arrays.asList("Salt, to taste", "1/0 tsp Salt", "2 tsp Salt", "Salt",
                        "1 to 2 tsp Salt", "1 to 2 tsp Salt", "1 cup", "1 cup"),
                GroceryAggregationUtil.aggregateIngredients(Arrays.asList(
                        "Salt, to taste", "1/0 tsp Salt", "1 tsp Salt", "Salt",
                        "1 to 2 tsp Salt", "1 to 2 tsp Salt", "1 tsp salt", "1 cup", "1 cup")));
    }

    @Test
    public void skipsNullAndBlankLinesWithoutMutatingInputs() {
        List<String> input = Collections.unmodifiableList(Arrays.asList(
                " 1 cup Milk ", null, " \t ", "2 cups milk", "  Sugar  "));
        assertEquals(Arrays.asList("3 cups Milk", "Sugar"),
                GroceryAggregationUtil.aggregateIngredients(input));
        assertEquals(Arrays.asList(" 1 cup Milk ", null, " \t ", "2 cups milk", "  Sugar  "), input);
        assertTrue(GroceryAggregationUtil.aggregateIngredients(null).isEmpty());
        assertTrue(GroceryAggregationUtil.aggregateIngredients(Collections.emptyList()).isEmpty());
    }

    @Test
    public void groceryMergeStillAcceptsFractionsThroughTheExistingEntryPoint() {
        GroceryItemEntity existing = new GroceryItemEntity("1 cup Milk", "Manual");
        GroceryItemEntity incoming = new GroceryItemEntity("½ cup milk", "Dinner");

        GroceryMergeAndAisleHelper.MergePlan plan = GroceryMergeAndAisleHelper.planMerge(
                Collections.singletonList(existing), Collections.singletonList(incoming));

        assertEquals(1, plan.mergedCount);
        assertEquals("1 1/2 cup Milk", plan.toUpdate.get(0).getName());
        assertEquals("1 cup Milk", existing.getName());
        assertEquals("½ cup milk", incoming.getName());
    }
}
