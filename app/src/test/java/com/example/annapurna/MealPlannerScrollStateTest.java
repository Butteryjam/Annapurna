// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MealPlannerScrollStateTest {

    private static final String[] DAYS = {"Monday", "Tuesday", "Wednesday", "Thursday",
            "Friday", "Saturday", "Sunday"};

    @Test
    public void firstVisitStartsAtTopAndDaysKeepIndependentPositions() {
        MealPlannerScrollState state = new MealPlannerScrollState(DAYS);
        assertEquals(0, state.positionFor("Monday"));
        state.markRestored("Monday");
        state.remember("Monday", 120);
        state.beginRestore();
        assertEquals(0, state.positionFor("Tuesday"));
        state.markRestored("Tuesday");
        state.remember("Tuesday", 240);
        state.beginRestore();
        assertEquals(120, state.positionFor("Monday"));
        state.markRestored("Monday");
        state.remember("Monday", 0);
        assertEquals(0, state.positionFor("Monday"));
        assertEquals(240, state.positionFor("Tuesday"));
        assertEquals(0, state.positionFor("Wednesday"));
    }

    @Test
    public void rapidSwitchDoesNotSaveAnUnrestoredViewport() {
        MealPlannerScrollState state = new MealPlannerScrollState(DAYS);
        state.markRestored("Monday");
        state.remember("Monday", 80);
        state.beginRestore();
        state.markRestored("Tuesday");
        state.remember("Tuesday", 200);
        state.beginRestore();
        assertTrue(state.needsRestore("Monday"));
        state.remember("Monday", 200);
        state.beginRestore();
        assertEquals(80, state.positionFor("Monday"));
        assertEquals(200, state.positionFor("Tuesday"));
        state.markRestored("Monday");
        assertFalse(state.needsRestore("Monday"));
    }

    @Test
    public void recreationRestoresAllSavedDaysWithoutSavingBeforeLayout() {
        MealPlannerScrollState first = new MealPlannerScrollState(DAYS);
        first.markRestored("Friday");
        first.remember("Friday", 300);
        first.beginRestore();
        first.markRestored("Sunday");
        first.remember("Sunday", 45);

        MealPlannerScrollState recreated = new MealPlannerScrollState(DAYS);
        recreated.restorePositions(first.snapshot());
        assertTrue(recreated.needsRestore("Sunday"));
        recreated.remember("Sunday", 0);
        assertEquals(45, recreated.positionFor("Sunday"));
        assertEquals(300, recreated.positionFor("Friday"));
        assertEquals(0, recreated.positionFor("Tuesday"));
    }

    @Test
    public void snapshotsDoNotAliasStateAndInvalidPositionsAreClamped() {
        MealPlannerScrollState state = new MealPlannerScrollState(DAYS);
        state.markRestored("Monday");
        state.remember("Monday", -50);
        assertEquals(0, state.positionFor("Monday"));
        state.remember("Monday", 75);
        int[] saved = state.snapshot();
        saved[0] = -5;
        assertEquals(75, state.positionFor("Monday"));
        state.restorePositions(saved);
        assertEquals(0, state.positionFor("Monday"));
        state.restorePositions(new int[]{999});
        assertEquals(0, state.positionFor("Monday"));
    }
}
