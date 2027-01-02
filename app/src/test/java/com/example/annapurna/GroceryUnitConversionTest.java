// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** Grocery weight and volume conversion, cross-unit merging, and unknown units. */
public class GroceryUnitConversionTest {

    private static String merge(String first, String second) {
        return GroceryMergeAndAisleHelper.mergeQuantityLabels(first, second);
    }

    private static GroceryItemEntity item(String name) {
        return new GroceryItemEntity(name, "Manual");
    }

    @Test
    public void weight_switchesToKilogramsAtOneThousandGrams() {
        assertEquals("999g", merge("500g", "499g"));
        assertEquals("1kg", merge("500g", "500g"));
        assertEquals("2.25kg", merge("2kg", "250g"));
    }

    @Test
    public void weight_acceptsUnitAliases() {
        assertEquals("300g", merge("100 gm", "200 grams"));
        assertEquals("2.5kg", merge("1 KG", "1.5 kgs"));
    }

    @Test
    public void volume_switchesToLitresAtOneThousandMillilitres() {
        assertEquals("999ml", merge("500ml", "499ml"));
        assertEquals("1l", merge("500ml", "500ml"));
        assertEquals("2.5l", merge("2 litres", "500 ml"));
    }

    @Test
    public void spoons_convertIntoTheLargerUnit() {
        assertEquals("2 tbsp", merge("1 tbsp", "3 tsp"));
        assertEquals("1 1/4 cup", merge("1 cup", "4 tbsp"));
    }

    @Test
    public void weightAndVolume_areNeverConvertedIntoEachOther() {
        assertEquals("500g + 500ml", merge("500g", "500ml"));
    }

    @Test
    public void unknownUnit_keepsOriginalQuantityAndUnit() {
        assertEquals("2 packet + 500g", merge("2 packet", "500g"));
        assertEquals("1 bunch + 2 packet", merge("1 bunch", "2 packet"));
    }

    @Test
    public void identicalUnknownUnit_addsWithoutConversion() {
        assertEquals("5 packet", merge("2 packet", "3 packet"));
    }

    @Test
    public void planMerge_sameItemInDifferentUnits_becomesOneRow() {
        GroceryMergeAndAisleHelper.MergePlan plan = GroceryMergeAndAisleHelper.planMerge(
                Collections.<GroceryItemEntity>emptyList(),
                Arrays.asList(item("500g Rice"), item("1kg rice"),
                        item("1l Milk"), item("Milk (250ml)")));

        assertEquals(2, plan.toInsert.size());
        assertEquals(2, plan.mergedCount);
        assertEquals("1.5kg Rice", plan.toInsert.get(0).getName());
        assertEquals("1.25l Milk", plan.toInsert.get(1).getName());
    }

    @Test
    public void planMerge_unknownUnitInName_leavesBothRowsUntouched() {
        GroceryMergeAndAisleHelper.MergePlan plan = GroceryMergeAndAisleHelper.planMerge(
                Collections.singletonList(item("500g Rice")),
                Collections.singletonList(item("2 packets Rice")));

        assertTrue(plan.toUpdate.isEmpty());
        assertEquals(1, plan.toInsert.size());
        assertEquals("2 packets Rice", plan.toInsert.get(0).getName());
    }
}