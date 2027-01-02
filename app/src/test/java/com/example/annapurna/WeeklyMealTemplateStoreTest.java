// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class WeeklyMealTemplateStoreTest {

    private static final String SAVED_WEEK = "2026-12-21";
    private static final String TARGET_WEEK = "2026-12-28";

    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("weekly_meal_templates", Context.MODE_PRIVATE).edit().clear().commit();
    }

    @Test
    public void savedWeekIsReadBackWithEverySlot() {
        assertTrue(WeeklyMealTemplateStore.save(context, "  Family week ", Arrays.asList(
                plan("Monday", "Breakfast", 1, "Poha"),
                plan("Sunday", "Dinner", 2, "Dal"))));

        List<WeeklyMealTemplateStore.Template> templates = WeeklyMealTemplateStore.list(context);
        assertEquals(1, templates.size());
        assertEquals("Family week", templates.get(0).name);
        assertEquals(2, templates.get(0).slots.size());
        assertEquals("Sunday", templates.get(0).slots.get(1).dayOfWeek);
        assertEquals("Dinner", templates.get(0).slots.get(1).mealType);
        assertEquals(2, templates.get(0).slots.get(1).recipeId);
    }

    @Test
    public void sameNameReplacesIgnoringCase() {
        WeeklyMealTemplateStore.save(context, "Family", Collections.singletonList(plan("Monday", "Lunch", 1, "Poha")));
        assertTrue(WeeklyMealTemplateStore.exists(context, " FAMILY "));
        WeeklyMealTemplateStore.save(context, "family", Collections.singletonList(plan("Monday", "Lunch", 2, "Dal")));

        List<WeeklyMealTemplateStore.Template> templates = WeeklyMealTemplateStore.list(context);
        assertEquals(1, templates.size());
        assertEquals("family", templates.get(0).name);
        assertEquals(2, templates.get(0).slots.get(0).recipeId);
    }

    @Test
    public void blankNameOrEmptyWeekIsNotSaved() {
        assertFalse(WeeklyMealTemplateStore.save(context, "  ",
                Collections.singletonList(plan("Monday", "Lunch", 1, "Poha"))));
        assertFalse(WeeklyMealTemplateStore.save(context, "Empty", Collections.<MealPlanEntity>emptyList()));
        assertTrue(WeeklyMealTemplateStore.list(context).isEmpty());
    }

    @Test
    public void deleteRemovesOnlyTheNamedTemplate() {
        WeeklyMealTemplateStore.save(context, "One", Collections.singletonList(plan("Monday", "Lunch", 1, "Poha")));
        WeeklyMealTemplateStore.save(context, "Two", Collections.singletonList(plan("Monday", "Lunch", 2, "Dal")));

        WeeklyMealTemplateStore.delete(context, "one");

        List<WeeklyMealTemplateStore.Template> templates = WeeklyMealTemplateStore.list(context);
        assertEquals(1, templates.size());
        assertEquals("Two", templates.get(0).name);
    }

    @Test
    public void unreadableDataIsTreatedAsNoTemplates() {
        context.getSharedPreferences("weekly_meal_templates", Context.MODE_PRIVATE)
                .edit().putString("templates", "not json").commit();
        assertTrue(WeeklyMealTemplateStore.list(context).isEmpty());
    }

    @Test
    public void resolveUsesTargetWeekAndCurrentNamesAndCountsDeletedRecipes() {
        WeeklyMealTemplateStore.save(context, "Family", Arrays.asList(
                plan("Monday", "Breakfast", 1, "Poha"),
                plan("Tuesday", "Lunch", 99, "Deleted recipe")));

        WeeklyMealTemplateStore.ResolvedWeek week = WeeklyMealTemplateStore.resolve(
                WeeklyMealTemplateStore.list(context).get(0),
                Collections.singletonList(recipe(1, "Kanda Poha")), TARGET_WEEK);

        assertEquals(1, week.skippedCount);
        assertEquals(1, week.plans.size());
        MealPlanEntity applied = week.plans.get(0);
        assertEquals(TARGET_WEEK, applied.getWeekStartDate());
        assertEquals("Monday", applied.getDayOfWeek());
        assertEquals("Breakfast", applied.getMealType());
        assertEquals(1, applied.getRecipeId());
        assertEquals("Kanda Poha", applied.getRecipeName());
    }

    private static MealPlanEntity plan(String day, String meal, int recipeId, String name) {
        return new MealPlanEntity(SAVED_WEEK, day, meal, recipeId, name);
    }

    private static RecipeEntity recipe(int id, String name) {
        RecipeEntity recipe = new RecipeEntity();
        recipe.setId(id);
        recipe.setName(name);
        return recipe;
    }
}
