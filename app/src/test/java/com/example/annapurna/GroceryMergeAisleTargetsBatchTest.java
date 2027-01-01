// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;

import androidx.room.Room;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Items 35, 31, 32, 25, and 15: aisle order wiring, grocery merge on add,
 * daily nutrition targets, batch receipt selection and merging, and the
 * first launch sample recipe offer rule.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class GroceryMergeAisleTargetsBatchTest {

    private AppDatabase db;
    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries().build();
    }

    @After
    public void tearDown() {
        db.close();
    }

    private static GroceryItemEntity item(int id, String name, boolean purchased) {
        GroceryItemEntity item = new GroceryItemEntity(name, "Manual");
        item.setId(id);
        item.setPurchased(purchased);
        return item;
    }

    // Item 31: quantity label merging across units.
    @Test
    public void mergeQuantityLabels_convertsWithinUnitFamilies() {
        assertEquals("450g", GroceryMergeAndAisleHelper.mergeQuantityLabels("200g", "250g"));
        assertEquals("1.5kg", GroceryMergeAndAisleHelper.mergeQuantityLabels("500g", "1kg"));
        assertEquals("750ml", GroceryMergeAndAisleHelper.mergeQuantityLabels("500ml", "250ml"));
        assertEquals("1.25l", GroceryMergeAndAisleHelper.mergeQuantityLabels("1l", "250ml"));
        assertEquals("1 1/2 cup", GroceryMergeAndAisleHelper.mergeQuantityLabels("1 cup", "1/2 cup"));
        assertEquals("1 1/8 cup", GroceryMergeAndAisleHelper.mergeQuantityLabels("1 cup", "2 tbsp"));
        assertEquals("2 1/3 tbsp", GroceryMergeAndAisleHelper.mergeQuantityLabels("2 tbsp", "1 tsp"));
        assertEquals("5", GroceryMergeAndAisleHelper.mergeQuantityLabels("2", "3"));
        assertEquals("200g + 1 cup",
                GroceryMergeAndAisleHelper.mergeQuantityLabels("200g", "1 cup"));
    }

    // Item 31: whole item merge planning.
    @Test
    public void planMerge_sumsQuantitiesAndKeepsExistingWording() {
        GroceryItemEntity existing = item(7, "200g Paneer", false);
        GroceryMergeAndAisleHelper.MergePlan plan = GroceryMergeAndAisleHelper.planMerge(
                Collections.singletonList(existing),
                Collections.singletonList(new GroceryItemEntity("300g paneer", "Curry")));

        assertEquals(0, plan.addedCount);
        assertEquals(1, plan.mergedCount);
        assertEquals(0, plan.duplicateCount);
        assertEquals(1, plan.toUpdate.size());
        assertEquals(7, plan.toUpdate.get(0).getId());
        assertEquals("500g Paneer", plan.toUpdate.get(0).getName());
        assertEquals("200g Paneer", existing.getName());
    }

    @Test
    public void planMerge_plainDuplicateAndQuantityUpgrade() {
        GroceryMergeAndAisleHelper.MergePlan dup = GroceryMergeAndAisleHelper.planMerge(
                Collections.singletonList(item(1, "Milk", false)),
                Collections.singletonList(new GroceryItemEntity(" milk ", "Manual")));
        assertEquals(1, dup.duplicateCount);
        assertTrue(dup.toInsert.isEmpty());
        assertTrue(dup.toUpdate.isEmpty());

        GroceryMergeAndAisleHelper.MergePlan upgrade = GroceryMergeAndAisleHelper.planMerge(
                Collections.singletonList(item(2, "Paneer", false)),
                Collections.singletonList(new GroceryItemEntity("Paneer 200g", "Curry")));
        assertEquals(1, upgrade.mergedCount);
        assertEquals("200g Paneer", upgrade.toUpdate.get(0).getName());

        GroceryMergeAndAisleHelper.MergePlan alreadyQuantified =
                GroceryMergeAndAisleHelper.planMerge(
                        Collections.singletonList(item(3, "200g Paneer", false)),
                        Collections.singletonList(new GroceryItemEntity("paneer", "Manual")));
        assertEquals(1, alreadyQuantified.duplicateCount);
        assertTrue(alreadyQuantified.toUpdate.isEmpty());
    }

    @Test
    public void planMerge_countsPluralsAndBatchDuplicates() {
        GroceryMergeAndAisleHelper.MergePlan plan = GroceryMergeAndAisleHelper.planMerge(
                Collections.singletonList(item(1, "2 Onions", false)),
                Arrays.asList(
                        new GroceryItemEntity("1 onion", "Curry"),
                        new GroceryItemEntity("Eggs 12", "Manual"),
                        new GroceryItemEntity("6 eggs", "Manual")));
        assertEquals(1, plan.addedCount);
        assertEquals(2, plan.mergedCount);
        assertEquals("3 Onions", plan.toUpdate.get(0).getName());
        assertEquals(1, plan.toInsert.size());
        assertEquals("18 Eggs", plan.toInsert.get(0).getName());
    }

    @Test
    public void planMerge_purchasedDoesNotBlockAndIncompatibleUnitsStaySeparate() {
        GroceryMergeAndAisleHelper.MergePlan plan = GroceryMergeAndAisleHelper.planMerge(
                Arrays.asList(item(1, "Milk", true), item(2, "200g Paneer", false)),
                Arrays.asList(
                        new GroceryItemEntity("Milk", "Manual"),
                        new GroceryItemEntity("1 cup paneer", "Curry")));
        assertEquals(2, plan.addedCount);
        assertEquals(0, plan.mergedCount);
        assertEquals(0, plan.duplicateCount);
        assertTrue(plan.toUpdate.isEmpty());
    }

    // Item 31: repository applies the merge to real rows.
    @Test
    public void repository_addOrMergeKeepsOneRowWithSummedQuantity() {
        GroceryRepository repository = new GroceryRepository(db);
        GroceryRepository.AddResult first = repository.addOrMerge("200g Paneer", "Curry");
        GroceryRepository.AddResult second = repository.addOrMerge("300g paneer", "Curry");
        GroceryRepository.AddResult plain = repository.addOrMerge("Paneer", "Manual");

        assertEquals(1, first.addedCount);
        assertEquals(1, second.mergedCount);
        assertEquals(1, plain.duplicateCount);
        List<GroceryItemEntity> rows = db.groceryDao().getAllGroceryItemsList();
        assertEquals(1, rows.size());
        assertEquals("500g Paneer", rows.get(0).getName());
        assertFalse(rows.get(0).isPurchased());
    }

    // Item 35: aisle order normalization, moving, persistence, sorting.
    @Test
    public void aisleOrder_normalizesLegacyNamesAndMovesWithinBounds() {
        assertEquals(
                Arrays.asList("Dairy", "Grains & Pulses", "General", "Produce", "Spices"),
                GroceryMergeAndAisleHelper.normalizeAisleOrder(
                        Arrays.asList("Dairy", "Grains", "Frozen", "Other", "Dairy", "Bogus")));
        assertEquals(GroceryMergeAndAisleHelper.DEFAULT_AISLE_ORDER,
                GroceryMergeAndAisleHelper.normalizeAisleOrder(null));

        List<String> moved = GroceryMergeAndAisleHelper.moveAisle(
                GroceryMergeAndAisleHelper.DEFAULT_AISLE_ORDER, 0, 1);
        assertEquals(Arrays.asList("Dairy", "Produce", "Spices", "Grains & Pulses", "General"),
                moved);
        assertEquals(GroceryMergeAndAisleHelper.DEFAULT_AISLE_ORDER,
                GroceryMergeAndAisleHelper.moveAisle(
                        GroceryMergeAndAisleHelper.DEFAULT_AISLE_ORDER, 0, -1));
    }

    @Test
    public void aisleOrder_savesLoadsAndDrivesCategorySort() {
        List<String> custom = Arrays.asList(
                "General", "Grains & Pulses", "Spices", "Dairy", "Produce");
        GroceryMergeAndAisleHelper.saveAisleOrder(context, custom);
        assertEquals(custom, GroceryMergeAndAisleHelper.loadAisleOrder(context));

        GroceryItemEntity tomato = item(1, "Tomato", false);
        GroceryItemEntity milk = item(2, "Milk", false);
        GroceryItemEntity soap = item(3, "Soap", false);
        GroceryItemEntity boughtMilk = item(4, "Butter", true);
        List<GroceryItemEntity> sorted = GroceryGroupingHelper.sortGroceryItems(
                Arrays.asList(tomato, milk, soap, boughtMilk),
                GroceryGroupingHelper.SORT_CATEGORY, custom);
        assertEquals(Arrays.asList(soap, milk, tomato, boughtMilk), sorted);

        String grouped = GroceryMergeAndAisleHelper.formatGroceryListByAisle(
                Arrays.asList(tomato, milk), custom, false);
        assertTrue(grouped.indexOf("Dairy:") < grouped.indexOf("Produce:"));
    }

    // Item 32: daily targets storage and progress math.
    @Test
    public void dailyTargets_defaultSaveLoadAndValidation() {
        MealPlannerNutritionHelper.DailyTargets defaults =
                MealPlannerNutritionHelper.loadTargets(context);
        assertEquals(2000, defaults.calories);
        assertEquals(60, defaults.protein);

        MealPlannerNutritionHelper.DailyTargets custom =
                new MealPlannerNutritionHelper.DailyTargets(1800, 90, 200, 55, 30);
        assertTrue(MealPlannerNutritionHelper.saveTargets(context, custom));
        MealPlannerNutritionHelper.DailyTargets loaded =
                MealPlannerNutritionHelper.loadTargets(context);
        assertEquals(1800, loaded.calories);
        assertEquals(90, loaded.protein);
        assertEquals(30, loaded.fiber);

        assertFalse(MealPlannerNutritionHelper.saveTargets(context,
                new MealPlannerNutritionHelper.DailyTargets(100, 90, 200, 55, 30)));
        assertEquals(1800, MealPlannerNutritionHelper.loadTargets(context).calories);

        assertEquals(50, MealPlannerNutritionHelper.percentOf(900, 1800));
        assertEquals(0, MealPlannerNutritionHelper.percentOf(900, 0));
        assertEquals(125, MealPlannerNutritionHelper.percentOf(2250, 1800));
    }

    // Item 25: batch selection cap and combined item merging.
    @Test
    public void batchSelection_capsAndDedupesInPickOrder() {
        List<String> picks = new ArrayList<>();
        picks.add("a");
        picks.add("a");
        picks.add(null);
        for (int i = 0; i < 15; i++) picks.add("photo" + i);
        List<String> capped = ReceiptScannerDialogHelper.capBatchSelection(picks);
        assertEquals(ReceiptScannerDialogHelper.MAX_BATCH_PHOTOS, capped.size());
        assertEquals("a", capped.get(0));
        assertEquals("photo8", capped.get(capped.size() - 1));
        assertTrue(ReceiptScannerDialogHelper.capBatchSelection(null).isEmpty());
    }

    @Test
    public void batchItems_foldAcrossPhotos() {
        List<BillTextParserUtil.ParsedBillItem> combined =
                ReceiptScannerDialogHelper.mergeBatchItems(Arrays.asList(
                        Arrays.asList(
                                new BillTextParserUtil.ParsedBillItem("Milk", "500ml"),
                                new BillTextParserUtil.ParsedBillItem("Bread", "1 pack")),
                        Collections.singletonList(
                                new BillTextParserUtil.ParsedBillItem("Milk", "500ml")),
                        null));
        assertEquals(2, combined.size());
        assertEquals("Milk", combined.get(0).name);
        assertEquals(2, combined.get(0).mergedCount);
        assertEquals("Bread", combined.get(1).name);
    }

    // Item 15: first launch offer rule.
    @Test
    public void sampleOffer_onlyOnceAndOnlyForEmptyVault() {
        assertTrue(SampleRecipeSeeder.shouldOfferOnFirstLaunch(false, 0));
        assertFalse(SampleRecipeSeeder.shouldOfferOnFirstLaunch(true, 0));
        assertFalse(SampleRecipeSeeder.shouldOfferOnFirstLaunch(false, 12));
        assertFalse(SampleRecipeSeeder.shouldOfferOnFirstLaunch(true, 12));
    }
}
