// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Computes daily and weekly nutrition totals, stores the user's own daily
 * calorie and macro targets, and filters meal plans by grocery generation
 * scope (Today, Next 3 days, Entire week). Targets are personal goals the
 * user sets; nothing here gives medical advice.
 */
public final class MealPlannerNutritionHelper {

    public static final String SCOPE_TODAY = "TODAY";
    public static final String SCOPE_NEXT_3_DAYS = "NEXT_3_DAYS";
    public static final String SCOPE_WEEK = "WEEK";

    private static final List<String> DAYS = Arrays.asList(
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    );

    public static final class NutritionTotals {
        public final double calories;
        public final double protein;
        public final double carbs;
        public final double fats;
        public final double fiber;

        public NutritionTotals(double calories, double protein, double carbs, double fats, double fiber) {
            this.calories = calories;
            this.protein = protein;
            this.carbs = carbs;
            this.fats = fats;
            this.fiber = fiber;
        }

        public String summaryText() {
            return String.format(Locale.ROOT,
                    "%.0f kcal | %.0fg P | %.0fg C | %.0fg F | %.0fg Fib",
                    calories, protein, carbs, fats, fiber);
        }
    }

    private MealPlannerNutritionHelper() {
    }

    // ------------------------------------------------------------------
    // Daily targets (item 32)
    // ------------------------------------------------------------------

    private static final String TARGET_PREFS = "meal_planner_targets";
    private static final String KEY_CALORIES = "target_calories";
    private static final String KEY_PROTEIN = "target_protein";
    private static final String KEY_CARBS = "target_carbs";
    private static final String KEY_FATS = "target_fats";
    private static final String KEY_FIBER = "target_fiber";

    /** The user's daily targets. Defaults match the old fixed reference. */
    public static final class DailyTargets {
        public final int calories;
        public final int protein;
        public final int carbs;
        public final int fats;
        public final int fiber;

        public DailyTargets(int calories, int protein, int carbs, int fats, int fiber) {
            this.calories = calories;
            this.protein = protein;
            this.carbs = carbs;
            this.fats = fats;
            this.fiber = fiber;
        }

        public boolean isValid() {
            return calories >= 500 && calories <= 10000
                    && protein >= 10 && protein <= 500
                    && carbs >= 20 && carbs <= 1000
                    && fats >= 10 && fats <= 500
                    && fiber >= 5 && fiber <= 200;
        }
    }

    public static DailyTargets defaultTargets() {
        return new DailyTargets(2000, 60, 250, 65, 28);
    }

    public static DailyTargets loadTargets(Context context) {
        DailyTargets defaults = defaultTargets();
        if (context == null) return defaults;
        SharedPreferences prefs = context.getSharedPreferences(TARGET_PREFS, Context.MODE_PRIVATE);
        DailyTargets loaded = new DailyTargets(
                prefs.getInt(KEY_CALORIES, defaults.calories),
                prefs.getInt(KEY_PROTEIN, defaults.protein),
                prefs.getInt(KEY_CARBS, defaults.carbs),
                prefs.getInt(KEY_FATS, defaults.fats),
                prefs.getInt(KEY_FIBER, defaults.fiber));
        return loaded.isValid() ? loaded : defaults;
    }

    /** Saves targets, returning false and saving nothing when out of range. */
    public static boolean saveTargets(Context context, DailyTargets targets) {
        if (context == null || targets == null || !targets.isValid()) return false;
        context.getSharedPreferences(TARGET_PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_CALORIES, targets.calories)
                .putInt(KEY_PROTEIN, targets.protein)
                .putInt(KEY_CARBS, targets.carbs)
                .putInt(KEY_FATS, targets.fats)
                .putInt(KEY_FIBER, targets.fiber)
                .apply();
        return true;
    }

    /** Whole percent of a target reached, capped display side by callers. */
    public static int percentOf(double actual, double target) {
        if (target <= 0 || actual <= 0) return 0;
        return (int) Math.round(actual * 100.0 / target);
    }


    public static NutritionTotals computeTotals(
            List<MealPlanEntity> plans, Map<Integer, RecipeEntity> recipesById) {
        double cal = 0, pro = 0, carb = 0, fat = 0, fib = 0;
        if (plans != null && recipesById != null) {
            for (MealPlanEntity plan : plans) {
                if (plan == null) continue;
                RecipeEntity recipe = recipesById.get(plan.getRecipeId());
                if (recipe == null) continue;
                cal += parseNum(recipe.getCalories());
                pro += parseNum(recipe.getProtein());
                carb += parseNum(recipe.getCarbs());
                fat += parseNum(recipe.getFats());
                fib += parseNum(recipe.getFiber());
            }
        }
        return new NutritionTotals(cal, pro, carb, fat, fib);
    }

    public static List<MealPlanEntity> filterByScope(
            List<MealPlanEntity> allPlans, String scope, String todayDayName) {
        List<MealPlanEntity> out = new ArrayList<>();
        if (allPlans == null || allPlans.isEmpty()) return out;
        if (SCOPE_WEEK.equals(scope)) {
            out.addAll(allPlans);
            return out;
        }
        int todayIdx = indexOfDay(todayDayName);
        if (todayIdx < 0) {
            out.addAll(allPlans);
            return out;
        }
        int span = SCOPE_TODAY.equals(scope) ? 1 : 3;
        List<String> allowedDays = new ArrayList<>();
        for (int i = 0; i < span; i++) {
            allowedDays.add(DAYS.get((todayIdx + i) % DAYS.size()).toLowerCase(Locale.ROOT));
        }
        for (MealPlanEntity plan : allPlans) {
            if (plan != null && plan.getDayOfWeek() != null
                    && allowedDays.contains(plan.getDayOfWeek().trim().toLowerCase(Locale.ROOT))) {
                out.add(plan);
            }
        }
        return out;
    }

    private static int indexOfDay(String dayName) {
        if (dayName == null) return -1;
        String target = dayName.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < DAYS.size(); i++) {
            if (DAYS.get(i).toLowerCase(Locale.ROOT).equals(target)) return i;
        }
        return -1;
    }

    private static double parseNum(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0.0;
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }
}
