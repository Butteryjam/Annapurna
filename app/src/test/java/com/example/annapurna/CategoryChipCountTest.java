// SPDX-License-Identifier: MIT
package com.example.annapurna;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class CategoryChipCountTest {

    @Test
    public void countRecipesForCategory_handlesNullAndEmptyList() {
        assertEquals(0, MainActivity.countRecipesForCategory(null, "ALL"));
        assertEquals(0, MainActivity.countRecipesForCategory(Collections.emptyList(), "ALL"));
        assertEquals(0, MainActivity.countRecipesForCategory(Collections.emptyList(), "Breakfast"));
    }

    @Test
    public void countRecipesForCategory_countsCategoriesFavoritesAndQuick() {
        RecipeEntity poha = new RecipeEntity("Poha", "Mom", "Breakfast", "");
        poha.setFavorite(true);
        poha.setPrepTimeMinutes(10);
        poha.setCookTimeMinutes(20); // 30m -> counts as QUICK

        RecipeEntity dal = new RecipeEntity("Dal", "Dadi", "Main Course", "");
        dal.setPrepTimeMinutes(15);
        dal.setCookTimeMinutes(16); // 31m -> NOT quick

        RecipeEntity samosa = new RecipeEntity("Samosa", "Chef", "Snacks", "");
        // 0m -> NOT quick

        List<RecipeEntity> recipes = Arrays.asList(poha, dal, samosa);

        assertEquals(3, MainActivity.countRecipesForCategory(recipes, "ALL"));
        assertEquals(1, MainActivity.countRecipesForCategory(recipes, "FAVORITES"));
        assertEquals(1, MainActivity.countRecipesForCategory(recipes, "QUICK"));
        assertEquals(1, MainActivity.countRecipesForCategory(recipes, "Breakfast"));
        assertEquals(1, MainActivity.countRecipesForCategory(recipes, "Main Course"));
        assertEquals(1, MainActivity.countRecipesForCategory(recipes, "Snacks"));
        assertEquals(0, MainActivity.countRecipesForCategory(recipes, "Side Dish"));
    }

    @Test
    public void countRecipesForCategory_handlesLegacyAliases() {
        RecipeEntity dessert = new RecipeEntity("Halwa", "Nani", "Dessert", "");
        RecipeEntity drink = new RecipeEntity("Lassi", "Mom", "beverage", "");

        List<RecipeEntity> recipes = Arrays.asList(dessert, drink);

        assertEquals(1, MainActivity.countRecipesForCategory(recipes, "Sweets"));
        assertEquals(1, MainActivity.countRecipesForCategory(recipes, "Beverages"));
    }
}