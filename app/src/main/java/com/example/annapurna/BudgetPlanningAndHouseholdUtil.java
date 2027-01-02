// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Offline unit converter, dish cost estimator, zero waste ranker, batch prep
 * Sunday sheet generator, household meal vote poll formatter, guest scaler,
 * meal rotation templates, restock cadence calculator, and fridge shelf store.
 */
public final class BudgetPlanningAndHouseholdUtil {

    private static final String TAG = "FridgeShelf";
    private static final String PREFS_FRIDGE = "leftover_fridge_shelf";
    private static final String KEY_LEFTOVERS = "items_v1";

    public static final List<String> BUILTIN_ROTATION_TEMPLATES = Collections.unmodifiableList(Arrays.asList(
            "Exam Week Quick Meals",
            "High Protein Cut Week",
            "Summer Light Meals",
            "Monsoon Comfort Week"
    ));

    public static final class LeftoverEntry {
        public final String dishName;
        public final long storedAtMillis;
        public final int bestWithinDays;

        public LeftoverEntry(String dishName, long storedAtMillis, int bestWithinDays) {
            this.dishName = dishName != null ? dishName.trim() : "";
            this.storedAtMillis = storedAtMillis;
            this.bestWithinDays = Math.max(1, bestWithinDays);
        }

        public long expiryMillis() {
            return storedAtMillis + bestWithinDays * 86_400_000L;
        }
    }

    private BudgetPlanningAndHouseholdUtil() {
    }

    /** Common offline kitchen conversions (katori, cup atta/rice, tbsp, tsp, C/F, oz/g, lb/kg). */
    public static double convertKitchenUnit(double value, String fromUnit, String toUnit) {
        if (fromUnit == null || toUnit == null) return value;
        String from = fromUnit.trim().toLowerCase(Locale.ROOT);
        String to = toUnit.trim().toLowerCase(Locale.ROOT);
        if (from.equals(to)) return value;
        if ("c".equals(from) && "f".equals(to)) return value * 9.0 / 5.0 + 32.0;
        if ("f".equals(from) && "c".equals(to)) return (value - 32.0) * 5.0 / 9.0;
        if ("katori".equals(from) && "ml".equals(to)) return value * 150.0;
        if ("cup_atta".equals(from) && "g".equals(to)) return value * 120.0;
        if ("cup_rice".equals(from) && "g".equals(to)) return value * 185.0;
        if ("tbsp".equals(from) && "ml".equals(to)) return value * 15.0;
        if ("tsp".equals(from) && "ml".equals(to)) return value * 5.0;
        if ("oz".equals(from) && "g".equals(to)) return value * 28.35;
        if ("g".equals(from) && "oz".equals(to)) return value / 28.35;
        if ("lb".equals(from) && "kg".equals(to)) return value * 0.4536;
        if ("kg".equals(from) && "lb".equals(to)) return value / 0.4536;
        return value;
    }

    /** Estimates rough dish cost from local user-entered unit prices keyed by ingredient name. */
    public static double estimateDishCost(String ingredients, Map<String, Double> unitPrices) {
        if (ingredients == null || unitPrices == null || unitPrices.isEmpty()) return 0.0;
        double total = 0.0;
        String lower = ingredients.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, Double> entry : unitPrices.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue() <= 0) continue;
            if (lower.contains(entry.getKey().toLowerCase(Locale.ROOT))) {
                total += entry.getValue();
            }
        }
        return total;
    }

    /** Ranks recipes higher when they use more expiring pantry items. */
    public static List<RecipeEntity> rankZeroWasteRecipes(
            List<RecipeEntity> recipes, List<PantryItemEntity> expiringItems) {
        List<RecipeEntity> ranked = new ArrayList<>();
        if (recipes == null) return ranked;
        ranked.addAll(recipes);
        if (expiringItems == null || expiringItems.isEmpty()) return ranked;
        Map<Integer, Integer> scores = new LinkedHashMap<>();
        for (RecipeEntity r : ranked) {
            int hits = 0;
            String ing = r.getIngredients() == null ? "" : r.getIngredients().toLowerCase(Locale.ROOT);
            for (PantryItemEntity p : expiringItems) {
                String n = p.getName() == null ? "" : p.getName().trim().toLowerCase(Locale.ROOT);
                if (!n.isEmpty() && ing.contains(n)) hits++;
            }
            scores.put(r.getId(), hits);
        }
        ranked.sort((a, b) -> Integer.compare(
                scores.getOrDefault(b.getId(), 0), scores.getOrDefault(a.getId(), 0)));
        return ranked;
    }

    /** Consolidates shared prep bases across weekday recipes for Sunday batch prep. */
    public static String buildBatchPrepSummary(List<RecipeEntity> recipes) {
        String[] staples = {"onion", "tomato", "garlic", "ginger", "coriander", "potato", "spinach"};
        Map<String, Integer> counts = new LinkedHashMap<>();
        if (recipes != null) {
            for (RecipeEntity r : recipes) {
                String ing = r.getIngredients() == null ? "" : r.getIngredients().toLowerCase(Locale.ROOT);
                for (String s : staples) {
                    if (ing.contains(s)) counts.put(s, counts.getOrDefault(s, 0) + 1);
                }
            }
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (e.getValue() >= 2) {
                sb.append("* Prep ").append(e.getKey()).append(" once (used in ")
                        .append(e.getValue()).append(" recipes)\n");
            }
        }
        return sb.length() == 0 ? "No overlapping prep staples found." : sb.toString().trim();
    }

    /** Formats a neat offline WhatsApp dinner poll text. */
    public static String formatMealVotePoll(List<RecipeEntity> options) {
        if (options == null || options.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("What should we cook tonight? Reply with a number:\n");
        int limit = Math.min(4, options.size());
        for (int i = 0; i < limit; i++) {
            sb.append(i + 1).append(". ").append(options.get(i).getName()).append('\n');
        }
        return sb.toString().trim();
    }

    public static int effectiveGuestServings(int adults, int kids) {
        return Math.max(1, Math.max(0, adults) + (int) Math.ceil(Math.max(0, kids) * 0.6));
    }

    /** Estimates average days between repeat purchases from epoch timestamps. */
    public static int estimateRestockDays(List<Long> purchaseTimestampsMillis) {
        if (purchaseTimestampsMillis == null || purchaseTimestampsMillis.size() < 2) return 0;
        List<Long> sorted = new ArrayList<>(purchaseTimestampsMillis);
        Collections.sort(sorted);
        long totalDiff = 0L;
        for (int i = 1; i < sorted.size(); i++) {
            totalDiff += Math.max(0L, sorted.get(i) - sorted.get(i - 1));
        }
        double avgDays = (totalDiff / (double) (sorted.size() - 1)) / 86_400_000.0;
        return Math.max(1, (int) Math.round(avgDays));
    }

    public static void addLeftoverToShelf(Context context, LeftoverEntry entry) {
        if (context == null || entry == null || entry.dishName.isEmpty()) return;
        List<LeftoverEntry> list = listLeftovers(context);
        list.add(0, entry);
        saveLeftovers(context, list);
    }

    public static List<LeftoverEntry> listLeftovers(Context context) {
        List<LeftoverEntry> out = new ArrayList<>();
        if (context == null) return out;
        String raw = context.getSharedPreferences(PREFS_FRIDGE, Context.MODE_PRIVATE)
                .getString(KEY_LEFTOVERS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String name = o.optString("dish", "").trim();
                if (!name.isEmpty()) {
                    out.add(new LeftoverEntry(name, o.optLong("storedAt", 0L), o.optInt("days", 3)));
                }
            }
        } catch (Exception e) {
            AppLog.warn(TAG, "Corrupt leftovers JSON", e);
        }
        return out;
    }

    private static void saveLeftovers(Context context, List<LeftoverEntry> entries) {
        JSONArray arr = new JSONArray();
        for (LeftoverEntry e : entries) {
            try {
                JSONObject o = new JSONObject();
                o.put("dish", e.dishName);
                o.put("storedAt", e.storedAtMillis);
                o.put("days", e.bestWithinDays);
                arr.put(o);
            } catch (Exception ex) {
                AppLog.warn(TAG, "Failed saving leftover entry", ex);
            }
        }
        context.getSharedPreferences(PREFS_FRIDGE, Context.MODE_PRIVATE)
                .edit().putString(KEY_LEFTOVERS, arr.toString()).apply();
    }
}
