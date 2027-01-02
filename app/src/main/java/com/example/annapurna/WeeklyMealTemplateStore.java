// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Local store for named Monday to Sunday meal plan templates (issue #204).
 * Slots refer to recipes by id, so a renamed recipe is applied under its
 * current name and a deleted one is skipped.
 */
public final class WeeklyMealTemplateStore {

    private static final String PREFS_NAME = "weekly_meal_templates";
    private static final String KEY_TEMPLATES = "templates";
    static final int MAX_NAME_LENGTH = 40;

    public static final class Slot {
        public final String dayOfWeek;
        public final String mealType;
        public final int recipeId;

        Slot(String dayOfWeek, String mealType, int recipeId) {
            this.dayOfWeek = dayOfWeek;
            this.mealType = mealType;
            this.recipeId = recipeId;
        }
    }

    public static final class Template {
        public final String name;
        public final List<Slot> slots;

        Template(String name, List<Slot> slots) {
            this.name = name;
            this.slots = slots;
        }
    }

    /** Meals ready to insert, plus how many slots were dropped because their recipe is gone. */
    public static final class ResolvedWeek {
        public final List<MealPlanEntity> plans;
        public final int skippedCount;

        ResolvedWeek(List<MealPlanEntity> plans, int skippedCount) {
            this.plans = plans;
            this.skippedCount = skippedCount;
        }
    }

    private WeeklyMealTemplateStore() {
    }

    /** Saves the week under {@code name}, replacing a template with the same name. */
    public static synchronized boolean save(Context context, String name, List<MealPlanEntity> plans) {
        String cleanName = cleanName(name);
        List<Slot> slots = toSlots(plans);
        if (context == null || cleanName.isEmpty() || slots.isEmpty()) return false;
        Map<String, Template> templates = loadMap(context);
        templates.put(normalizeKey(cleanName), new Template(cleanName, slots));
        persist(context, templates);
        return true;
    }

    public static synchronized void delete(Context context, String name) {
        if (context == null) return;
        Map<String, Template> templates = loadMap(context);
        if (templates.remove(normalizeKey(name)) != null) {
            persist(context, templates);
        }
    }

    public static synchronized boolean exists(Context context, String name) {
        return context != null && loadMap(context).containsKey(normalizeKey(name));
    }

    public static synchronized List<Template> list(Context context) {
        if (context == null) return new ArrayList<>();
        return new ArrayList<>(loadMap(context).values());
    }

    /** Turns a template into meal plans for {@code weekStartDate}, skipping deleted recipes. */
    public static ResolvedWeek resolve(Template template, List<RecipeEntity> recipes, String weekStartDate) {
        Map<Integer, RecipeEntity> recipesById = new HashMap<>();
        for (RecipeEntity recipe : recipes) {
            recipesById.put(recipe.getId(), recipe);
        }
        List<MealPlanEntity> plans = new ArrayList<>();
        int skipped = 0;
        for (Slot slot : template.slots) {
            RecipeEntity recipe = recipesById.get(slot.recipeId);
            if (recipe == null) {
                skipped++;
                continue;
            }
            plans.add(new MealPlanEntity(
                    weekStartDate, slot.dayOfWeek, slot.mealType, recipe.getId(), recipe.getName()));
        }
        return new ResolvedWeek(plans, skipped);
    }

    static String cleanName(String name) {
        return name == null ? "" : name.trim();
    }

    private static String normalizeKey(String name) {
        return cleanName(name).toLowerCase(Locale.ROOT);
    }

    private static List<Slot> toSlots(List<MealPlanEntity> plans) {
        List<Slot> slots = new ArrayList<>();
        if (plans == null) return slots;
        for (MealPlanEntity plan : plans) {
            addSlotIfValid(slots, plan.getDayOfWeek(), plan.getMealType(), plan.getRecipeId());
        }
        return slots;
    }

    private static void addSlotIfValid(List<Slot> slots, String day, String mealType, int recipeId) {
        if (day == null || day.isEmpty() || mealType == null || mealType.isEmpty() || recipeId <= 0) return;
        slots.add(new Slot(day, mealType, recipeId));
    }

    private static Map<String, Template> loadMap(Context context) {
        Map<String, Template> templates = new LinkedHashMap<>();
        try {
            JSONArray array = new JSONArray(prefs(context).getString(KEY_TEMPLATES, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                String name = cleanName(obj.optString("name", ""));
                JSONArray slotArray = obj.optJSONArray("slots");
                if (name.isEmpty() || slotArray == null) continue;
                List<Slot> slots = new ArrayList<>();
                for (int j = 0; j < slotArray.length(); j++) {
                    JSONObject slot = slotArray.optJSONObject(j);
                    if (slot == null) continue;
                    addSlotIfValid(slots, slot.optString("day", ""),
                            slot.optString("meal", ""), slot.optInt("recipeId", 0));
                }
                if (!slots.isEmpty()) {
                    templates.put(normalizeKey(name), new Template(name, slots));
                }
            }
        } catch (JSONException ignored) {
            // Unreadable data is treated as having no saved templates.
        }
        return templates;
    }

    private static void persist(Context context, Map<String, Template> templates) {
        JSONArray array = new JSONArray();
        try {
            for (Template template : templates.values()) {
                JSONArray slotArray = new JSONArray();
                for (Slot slot : template.slots) {
                    slotArray.put(new JSONObject()
                            .put("day", slot.dayOfWeek)
                            .put("meal", slot.mealType)
                            .put("recipeId", slot.recipeId));
                }
                array.put(new JSONObject().put("name", template.name).put("slots", slotArray));
            }
        } catch (JSONException e) {
            return;
        }
        prefs(context).edit().putString(KEY_TEMPLATES, array.toString()).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
