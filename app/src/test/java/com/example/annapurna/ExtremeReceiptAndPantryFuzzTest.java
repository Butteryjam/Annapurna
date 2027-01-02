// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ExtremeReceiptAndPantryFuzzTest {

    // =========================================================================
    // FEATURE 1: EXTREME RECEIPT SCANNING & BILL PARSING FUZZING
    // =========================================================================

    @Test
    public void testReceiptParsingWithEmptyOrNullInput() {
        List<BillTextParserUtil.ParsedBillItem> nullResult = BillTextParserUtil.parseBillText(null);
        assertNotNull(nullResult);
        assertTrue(nullResult.isEmpty());

        List<BillTextParserUtil.ParsedBillItem> emptyResult = BillTextParserUtil.parseBillText("");
        assertNotNull(emptyResult);
        assertTrue(emptyResult.isEmpty());

        List<BillTextParserUtil.ParsedBillItem> whitespaceResult = BillTextParserUtil.parseBillText("   \n\t  \n  ");
        assertNotNull(whitespaceResult);
        assertTrue(whitespaceResult.isEmpty());
    }

    @Test
    public void testReceiptParsingWithMassiveJunkTextAndHeaderFooterNoise() {
        StringBuilder sb = new StringBuilder();
        sb.append("WELCOME TO DMART SUPERMARKET\n");
        sb.append("GSTIN: 27AAAAA0000A1Z5\n");
        sb.append("DATE: 12/05/2026 TIME: 14:30\n");
        sb.append("----------------------------------\n");

        // Add 2,000 lines of noise (disclaimers, store rules)
        for (int i = 0; i < 2000; i++) {
            sb.append("NOISE LINE ").append(i).append(" THANK YOU FOR SHOPPING TAX RATE 0%\n");
        }

        // Add valid food items
        sb.append("Amul Butter 500g ₹ 275.00\n");
        sb.append("Aashirvaad Atta 5kg ₹ 320.00\n");
        sb.append("Tata Salt 1kg ₹ 28.00\n");
        sb.append("----------------------------------\n");
        sb.append("SUBTOTAL: 623.00\n");
        sb.append("TOTAL SAVINGS: 45.00\n");
        sb.append("THANK YOU VISIT AGAIN\n");

        List<BillTextParserUtil.ParsedBillItem> items = BillTextParserUtil.parseBillText(sb.toString());
        assertNotNull(items);
        assertFalse(items.isEmpty());
        assertTrue(items.size() >= 3);

        // Verify brand stripping on items
        boolean foundAtta = false;
        for (BillTextParserUtil.ParsedBillItem item : items) {
            if (item.name.contains("Atta") || item.name.contains("Aashirvaad")) {
                foundAtta = true;
                break;
            }
        }
        assertTrue("Atta item should be parsed despite 2,000 lines of noise", foundAtta);
    }

    @Test
    public void testReceiptParsingWithExtremePricesAndCurrencyTokens() {
        String receipt = "Milk 1L $ 50.00 ₹ 50.00 EUR 50.00\n" +
                "Rice 5kg ₹ -150.00\n" +
                "Paneer 200g ₹ 9999999.00\n" +
                "Sugar 1kg ₹ 0.00";

        List<BillTextParserUtil.ParsedBillItem> items = BillTextParserUtil.parseBillText(receipt);
        assertNotNull(items);
        // Ensure no crash occurs when multiple currencies or extreme numbers are present
        for (BillTextParserUtil.ParsedBillItem item : items) {
            assertNotNull(item.name);
            assertNotNull(item.quantity);
        }
    }

    @Test
    public void testReceiptParsingDuplicateItemConsolidation() {
        BillTextParserUtil.ParsedBillItem item1 = new BillTextParserUtil.ParsedBillItem("Milk", "500ml");
        BillTextParserUtil.ParsedBillItem item2 = new BillTextParserUtil.ParsedBillItem("Milk", "500ml");
        BillTextParserUtil.ParsedBillItem item3 = new BillTextParserUtil.ParsedBillItem("Milk", "1L");

        List<BillTextParserUtil.ParsedBillItem> merged =
                ReceiptAdvancedParserUtil.mergeMultiPhotoBillItems(
                        Arrays.asList(item1, item2),
                        Collections.singletonList(item3));

        assertNotNull(merged);
        assertFalse(merged.isEmpty());
        // Verify milk entries were handled without throwing duplicate key exceptions
        assertTrue(merged.size() <= 2);
    }

    // =========================================================================
    // FEATURE 2: EXTREME "WHAT CAN I COOK?" PANTRY MATCHING FUZZING
    // =========================================================================

    @Test
    public void testPantryMatchingWithEmptyOrNullRecipeAndPantry() {
        RecipeEntity r = new RecipeEntity("Test", "Chef", "Main Course", "");
        r.setId(1);

        // Null recipe list
        List<PantryMatchIntelligenceUtil.RichRecipeMatch> m1 =
                PantryMatchIntelligenceUtil.matchAdvanced(
                        null,
                        Collections.singletonList(new PantryItemEntity("Paneer", "200g")),
                        null,
                        new PantryMatchIntelligenceUtil.MatchOptions());
        assertNotNull(m1);
        assertTrue(m1.isEmpty());

        // Null pantry list
        List<PantryMatchIntelligenceUtil.RichRecipeMatch> m2 =
                PantryMatchIntelligenceUtil.matchAdvanced(
                        Collections.singletonList(r),
                        null,
                        null,
                        new PantryMatchIntelligenceUtil.MatchOptions());
        assertNotNull(m2);
        assertTrue(m2.isEmpty());
    }

    @Test
    public void testPantryMatchingWithMalformedRecipeAndPantryStrings() {
        RecipeEntity corruptRecipe = new RecipeEntity(null, null, null, null);
        corruptRecipe.setId(99);
        corruptRecipe.setIngredients("  \n\t  \n");

        PantryItemEntity corruptItem1 = new PantryItemEntity(null, null);
        PantryItemEntity corruptItem2 = new PantryItemEntity("   ", "   ");
        PantryItemEntity corruptItem3 = new PantryItemEntity("<script>alert(1)</script>", "10kg");

        List<PantryMatchIntelligenceUtil.RichRecipeMatch> matches =
                PantryMatchIntelligenceUtil.matchAdvanced(
                        Collections.singletonList(corruptRecipe),
                        Arrays.asList(corruptItem1, corruptItem2, corruptItem3),
                        null,
                        new PantryMatchIntelligenceUtil.MatchOptions());

        assertNotNull(matches);
        // Corrupt recipes without parseable ingredient tokens are safely filtered out
        assertTrue("Corrupt recipes without ingredients should return empty match results", matches.isEmpty());
    }

    @Test
    public void testPantryMatchingPerformanceAtScale() {
        // Create 50 recipes with 10 ingredients each
        List<RecipeEntity> recipes = new ArrayList<>();
        for (int i = 1; i <= 50; i++) {
            RecipeEntity r = new RecipeEntity("Recipe " + i, "Chef", "Category " + (i % 5), "");
            r.setId(i);
            r.setServings(4);
            r.setPrepTimeMinutes(10);
            r.setCookTimeMinutes(20);
            r.setIngredients("Ingredient " + i + "\nSalt\nTurmeric\nOil\nOnion\nGarlic\nWater\nSpice " + i + "\nHerb " + i + "\nGhee");
            recipes.add(r);
        }

        // Create 50 pantry items
        List<PantryItemEntity> pantry = new ArrayList<>();
        pantry.add(new PantryItemEntity("Salt", "1kg"));
        pantry.add(new PantryItemEntity("Turmeric", "200g"));
        pantry.add(new PantryItemEntity("Oil", "1L"));
        pantry.add(new PantryItemEntity("Onion", "2kg"));
        pantry.add(new PantryItemEntity("Garlic", "100g"));
        pantry.add(new PantryItemEntity("Ghee", "500g"));

        for (int i = 1; i <= 44; i++) {
            pantry.add(new PantryItemEntity("Ingredient " + i, "500g"));
        }

        long start = System.currentTimeMillis();
        List<PantryMatchIntelligenceUtil.RichRecipeMatch> matches =
                PantryMatchIntelligenceUtil.matchAdvanced(
                        recipes,
                        pantry,
                        null,
                        new PantryMatchIntelligenceUtil.MatchOptions());
        long duration = System.currentTimeMillis() - start;

        assertNotNull(matches);
        assertEquals(50, matches.size());
        assertTrue("Matching 50 recipes against 50 pantry items should complete under 3,000ms",
                duration < 3000);
    }
}
