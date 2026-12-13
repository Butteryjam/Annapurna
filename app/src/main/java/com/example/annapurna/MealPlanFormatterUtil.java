// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java formatter for single-day and weekly meal plan share summaries.
 */
public final class MealPlanFormatterUtil {

    public static final String[] CANONICAL_MEAL_TYPES = new String[]{
            "Breakfast", "Lunch", "Snacks", "Dinner"
    };

    public interface LocalizationProvider {
        String localizeDay(String canonicalDay);
        String localizeMealType(String canonicalMealType);
    }

    private MealPlanFormatterUtil() {
    }

    public static String formatSingleDayPlan(
            String dayHeader,
            List<MealPlanEntity> dayPlans,
            String flexibleRestLabel,
            String footer,
            LocalizationProvider localizer
    ) {
        if (dayPlans == null || dayPlans.isEmpty()) {
            return "";
        }

        Map<String, String> mealsByType = new HashMap<>();
        for (MealPlanEntity plan : dayPlans) {
            if (plan != null && plan.getMealType() != null && plan.getRecipeName() != null) {
                mealsByType.put(plan.getMealType().trim().toLowerCase(Locale.ROOT), plan.getRecipeName().trim());
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("*").append(safe(dayHeader)).append("*\n\n");

        for (String mealType : CANONICAL_MEAL_TYPES) {
            String mealLabel = localizer != null ? localizer.localizeMealType(mealType) : mealType;
            String plannedName = mealsByType.get(mealType.toLowerCase(Locale.ROOT));
            String value = (plannedName != null && !plannedName.isEmpty()) ? plannedName : safe(flexibleRestLabel);
            sb.append(" • ").append(mealLabel).append(": ").append(value).append("\n");
        }

        sb.append("\n").append(safe(footer));
        return sb.toString();
    }

    public static String formatWeeklyPlan(
            String weeklyTitle,
            String[] canonicalDays,
            List<MealPlanEntity> allPlans,
            String flexibleRestLabel,
            String footer,
            LocalizationProvider localizer
    ) {
        if (allPlans == null || allPlans.isEmpty() || canonicalDays == null) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("*").append(safe(weeklyTitle)).append("*\n\n");

        for (String day : canonicalDays) {
            String dayLabel = localizer != null ? localizer.localizeDay(day) : day;
            sb.append("*").append(dayLabel).append("*\n");
            boolean hasAny = false;
            for (MealPlanEntity plan : allPlans) {
                if (plan != null && day.equalsIgnoreCase(plan.getDayOfWeek())) {
                    String mealLabel = localizer != null ? localizer.localizeMealType(plan.getMealType()) : plan.getMealType();
                    sb.append(" • ").append(mealLabel).append(": ").append(safe(plan.getRecipeName())).append("\n");
                    hasAny = true;
                }
            }
            if (!hasAny) {
                sb.append(" • ").append(safe(flexibleRestLabel)).append("\n");
            }
            sb.append("\n");
        }

        sb.append(safe(footer));
        return sb.toString();
    }

    private static String safe(String val) {
        return val != null ? val : "";
    }
}
