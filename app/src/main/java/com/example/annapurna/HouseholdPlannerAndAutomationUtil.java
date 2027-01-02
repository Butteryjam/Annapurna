// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Household meal planning automation utilities: RFC 5545 ICS calendar export,
 * recurring weekly slot rules, tiffin packing checklist, guest dietary conflict
 * matrix, potluck invite formatter, meal plan week shift/rotation, and pantry
 * staple burn rate prediction.
 */
public final class HouseholdPlannerAndAutomationUtil {

    private static final String TAG_PLANNER_RULES = "PlannerRules";
    private static final String TAG_TIFFIN_CHECKLIST = "TiffinChecklist";
    private static final String PREFS_PLANNER_EXT = "household_planner_ext";
    private static final String KEY_RECURRING_RULES = "recurring_rules_v1";
    private static final String KEY_TIFFIN_CHECKLIST = "tiffin_checklist_v1";

    public static final List<String> WEEK_DAYS = Collections.unmodifiableList(Arrays.asList(
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"));

    public static final List<String> DEFAULT_TIFFIN_ITEMS = Collections.unmodifiableList(Arrays.asList(
            "Main steel box",
            "Side box or chutney jar",
            "Spoon and fork",
            "Napkin",
            "Fresh fruit or salad",
            "Water bottle"
    ));

    public static final class RecurringMealRule {
        public final String dayOfWeek;
        public final String mealType;
        public final int recipeId;
        public final String recipeName;

        public RecurringMealRule(String dayOfWeek, String mealType, int recipeId, String recipeName) {
            this.dayOfWeek = nonNull(dayOfWeek);
            this.mealType = nonNull(mealType);
            this.recipeId = recipeId;
            this.recipeName = nonNull(recipeName);
        }
    }

    public static final class TiffinPackingItem {
        public final String label;
        public boolean packed;

        public TiffinPackingItem(String label, boolean packed) {
            this.label = nonNull(label).trim();
            this.packed = packed;
        }
    }

    private HouseholdPlannerAndAutomationUtil() {
    }

    /** Generates an RFC 5545 compliant ICS calendar text for the weekly meal plan. */
    public static String buildMealPlanIcs(
            List<MealPlanEntity> plans,
            String calendarName,
            int startYear,
            int startMonth1To12,
            int startDayOfMonth) {
        String safeCal = escapeIcs(nonEmpty(calendarName, "Annapurna Meal Plan"));
        StringBuilder sb = new StringBuilder();
        sb.append("BEGIN:VCALENDAR\r\n")
                .append("VERSION:2.0\r\n")
                .append("PRODID:-//Annapurna//Meal Planner//EN\r\n")
                .append("X-WR-CALNAME:").append(safeCal).append("\r\n");

        if (plans != null) {
            int idx = 0;
            for (MealPlanEntity plan : plans) {
                if (plan == null) continue;
                int offset = dayOffset(plan.getDayOfWeek());
                Calendar cal = Calendar.getInstance();
                cal.clear();
                cal.set(startYear, Math.max(0, startMonth1To12 - 1), startDayOfMonth);
                cal.add(Calendar.DAY_OF_MONTH, offset);
                String dateStr = String.format(Locale.ROOT, "%04d%02d%02d",
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH) + 1,
                        cal.get(Calendar.DAY_OF_MONTH));
                String summary = escapeIcs(nonEmpty(plan.getMealType(), "Meal")
                        + ": " + nonEmpty(plan.getRecipeName(), "Recipe"));
                sb.append("BEGIN:VEVENT\r\n")
                        .append("UID:annapurna-").append(dateStr).append('-').append(idx++).append("@local\r\n")
                        .append("DTSTART;VALUE=DATE:").append(dateStr).append("\r\n")
                        .append("SUMMARY:").append(summary).append("\r\n")
                        .append("END:VEVENT\r\n");
            }
        }
        sb.append("END:VCALENDAR\r\n");
        return sb.toString();
    }

    /** Saves recurring meal slot rules locally in SharedPreferences. */
    public static void saveRecurringRules(Context context, List<RecurringMealRule> rules) {
        if (context == null) return;
        JSONArray arr = new JSONArray();
        if (rules != null) {
            for (RecurringMealRule r : rules) {
                if (r == null) continue;
                try {
                    JSONObject o = new JSONObject();
                    o.put("day", r.dayOfWeek);
                    o.put("type", r.mealType);
                    o.put("id", r.recipeId);
                    o.put("name", r.recipeName);
                    arr.put(o);
                } catch (Exception e) {
                    AppLog.warn(TAG_PLANNER_RULES, "Failed serializing recurring rule", e);
                }
            }
        }
        context.getSharedPreferences(PREFS_PLANNER_EXT, Context.MODE_PRIVATE)
                .edit().putString(KEY_RECURRING_RULES, arr.toString()).apply();
    }

    public static List<RecurringMealRule> loadRecurringRules(Context context) {
        List<RecurringMealRule> out = new ArrayList<>();
        if (context == null) return out;
        String raw = context.getSharedPreferences(PREFS_PLANNER_EXT, Context.MODE_PRIVATE)
                .getString(KEY_RECURRING_RULES, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                out.add(new RecurringMealRule(
                        o.optString("day", ""),
                        o.optString("type", ""),
                        o.optInt("id", 0),
                        o.optString("name", "")));
            }
        } catch (Exception e) {
            AppLog.warn(TAG_PLANNER_RULES, "Failed reading recurring rules", e);
        }
        return out;
    }

    /** Fills only empty planner slots using saved recurring meal rules. */
    public static List<MealPlanEntity> applyRecurringRules(
            List<MealPlanEntity> existingPlans, List<RecurringMealRule> rules) {
        List<MealPlanEntity> result = new ArrayList<>();
        Map<String, Boolean> occupied = new HashMap<>();
        if (existingPlans != null) {
            for (MealPlanEntity p : existingPlans) {
                if (p != null) {
                    result.add(p);
                    occupied.put(slotKey(p.getDayOfWeek(), p.getMealType()), Boolean.TRUE);
                }
            }
        }
        if (rules != null) {
            for (RecurringMealRule r : rules) {
                if (r == null) continue;
                String key = slotKey(r.dayOfWeek, r.mealType);
                if (!occupied.containsKey(key)) {
                    result.add(new MealPlanEntity(r.dayOfWeek, r.mealType, r.recipeId, r.recipeName));
                    occupied.put(key, Boolean.TRUE);
                }
            }
        }
        return result;
    }

    public static void saveTiffinChecklist(Context context, List<TiffinPackingItem> items) {
        if (context == null) return;
        JSONArray arr = new JSONArray();
        if (items != null) {
            for (TiffinPackingItem item : items) {
                if (item == null || item.label.isEmpty()) continue;
                try {
                    JSONObject o = new JSONObject();
                    o.put("label", item.label);
                    o.put("packed", item.packed);
                    arr.put(o);
                } catch (Exception e) {
                    AppLog.warn(TAG_TIFFIN_CHECKLIST, "Failed encoding tiffin item", e);
                }
            }
        }
        context.getSharedPreferences(PREFS_PLANNER_EXT, Context.MODE_PRIVATE)
                .edit().putString(KEY_TIFFIN_CHECKLIST, arr.toString()).apply();
    }

    public static List<TiffinPackingItem> loadTiffinChecklist(Context context) {
        List<TiffinPackingItem> out = new ArrayList<>();
        if (context == null) return out;
        String raw = context.getSharedPreferences(PREFS_PLANNER_EXT, Context.MODE_PRIVATE)
                .getString(KEY_TIFFIN_CHECKLIST, "");
        if (raw.isEmpty()) {
            for (String label : DEFAULT_TIFFIN_ITEMS) {
                out.add(new TiffinPackingItem(label, false));
            }
            return out;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String label = o.optString("label", "").trim();
                if (!label.isEmpty()) {
                    out.add(new TiffinPackingItem(label, o.optBoolean("packed", false)));
                }
            }
        } catch (Exception e) {
            AppLog.warn(TAG_TIFFIN_CHECKLIST, "Failed decoding tiffin checklist", e);
        }
        return out;
    }

    /** Returns recipes that pass every selected guest dietary constraint simultaneously. */
    public static List<RecipeEntity> filterSafeRecipesForGuests(
            List<RecipeEntity> recipes, List<String> requiredGuestTags) {
        List<RecipeEntity> safe = new ArrayList<>();
        if (recipes == null) return safe;
        for (RecipeEntity r : recipes) {
            if (r == null) continue;
            boolean ok = true;
            if (requiredGuestTags != null) {
                for (String tag : requiredGuestTags) {
                    if (tag == null || tag.trim().isEmpty()) continue;
                    if (!WellnessNutritionAndGroceryUtil.auditDietaryTag(r, tag).passed) {
                        ok = false;
                        break;
                    }
                }
            }
            if (ok) safe.add(r);
        }
        return safe;
    }

    /** Builds a clean offline WhatsApp invite summary for a dinner party or potluck. */
    public static String buildPotluckInviteText(
            String eventTitle, String hostName, int headcount,
            List<String> dishAssignments, String utensilsNote) {
        StringBuilder sb = new StringBuilder();
        sb.append(nonEmpty(eventTitle, "Dinner Gathering")).append('\n');
        if (hostName != null && !hostName.trim().isEmpty()) {
            sb.append("Host: ").append(hostName.trim()).append('\n');
        }
        sb.append("Guests: ").append(Math.max(1, headcount)).append('\n');
        if (dishAssignments != null && !dishAssignments.isEmpty()) {
            sb.append("\nMenu and assignments:\n");
            for (String line : dishAssignments) {
                if (line != null && !line.trim().isEmpty()) {
                    sb.append("* ").append(line.trim()).append('\n');
                }
            }
        }
        if (utensilsNote != null && !utensilsNote.trim().isEmpty()) {
            sb.append("\nServing notes: ").append(utensilsNote.trim());
        }
        return sb.toString().trim();
    }

    /** Rotates weekly meal plans forward by a number of days (e.g. 1 day or 4 week cycle offset). */
    public static List<MealPlanEntity> shiftMealPlanDays(List<MealPlanEntity> plans, int dayShift) {
        List<MealPlanEntity> out = new ArrayList<>();
        if (plans == null) return out;
        int n = WEEK_DAYS.size();
        for (MealPlanEntity p : plans) {
            if (p == null) continue;
            int idx = dayOffset(p.getDayOfWeek());
            int shifted = ((idx + dayShift) % n + n) % n;
            out.add(new MealPlanEntity(p.getWeekStartDate(), WEEK_DAYS.get(shifted), p.getMealType(), p.getRecipeId(), p.getRecipeName()));
        }
        return out;
    }

    /** Predicts available pantry items likely running low based on recent cooking frequency. */
    public static List<String> predictLowStockStaples(
            List<RecipeEntity> recipes, List<PantryItemEntity> pantryItems, long nowMillis, int windowDays) {
        List<String> warnings = new ArrayList<>();
        if (recipes == null || pantryItems == null) return warnings;
        long cutoff = nowMillis - Math.max(1, windowDays) * 86_400_000L;
        Map<String, Integer> usage = new HashMap<>();
        for (RecipeEntity r : recipes) {
            if (r == null || r.getCookCount() < 2) continue;
            if (r.getLastCookedAtMillis() > 0 && r.getLastCookedAtMillis() < cutoff) continue;
            String ing = nonNull(r.getIngredients()).toLowerCase(Locale.ROOT);
            for (PantryItemEntity p : pantryItems) {
                if (p == null || !p.isAvailable() || p.getName() == null) continue;
                String name = p.getName().trim();
                if (!name.isEmpty() && ing.contains(name.toLowerCase(Locale.ROOT))) {
                    usage.put(name, usage.getOrDefault(name, 0) + Math.max(1, r.getCookCount()));
                }
            }
        }
        for (Map.Entry<String, Integer> e : usage.entrySet()) {
            if (e.getValue() >= 3) warnings.add(e.getKey());
        }
        Collections.sort(warnings);
        return warnings;
    }

    private static int dayOffset(String dayName) {
        if (dayName == null) return 0;
        String lower = dayName.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < WEEK_DAYS.size(); i++) {
            if (WEEK_DAYS.get(i).toLowerCase(Locale.ROOT).equals(lower)) return i;
        }
        return 0;
    }

    private static String slotKey(String day, String type) {
        return nonNull(day).trim().toLowerCase(Locale.ROOT) + "|"
                + nonNull(type).trim().toLowerCase(Locale.ROOT);
    }

    private static String nonNull(String s) { return s == null ? "" : s; }
    private static String nonEmpty(String s, String fb) {
        return (s == null || s.trim().isEmpty()) ? fb : s.trim();
    }

    private static String escapeIcs(String raw) {
        return raw.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace("\r\n", "\\n")
                .replace("\n", "\\n");
    }
}
