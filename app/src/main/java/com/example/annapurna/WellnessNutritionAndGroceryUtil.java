// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Offline nutrition intelligence, wellness companions, and smart grocery store
 * helpers: weekly macro adherence, balanced plate suggestions, oil/ghee/salt
 * weekly totals, explainable dietary auto tagging, hydration counter, fasting
 * schedule hints, portion intake scaling, widget checklist summary, barcode
 * cache, multi shop grocery splitting, price history spikes, dynamic shortcut
 * specs, and bulk buy unit price comparison.
 */
public final class WellnessNutritionAndGroceryUtil {

    private static final String TAG = "PriceHistory";
    private static final String PREFS_WELLNESS = "wellness_grocery_ext";
    private static final String KEY_WATER_GLASSES = "water_glasses_count";
    private static final String PREFS_BARCODES = "offline_barcode_cache";
    private static final String PREFS_PRICES = "staple_price_history";

    public static final String TAG_JAIN = "Jain";
    public static final String TAG_SATTVIC = "Sattvic";
    public static final String TAG_KETO = "Keto";
    public static final String TAG_DIABETIC = "Diabetic Friendly";
    public static final String TAG_VEGAN = "Vegan";
    public static final String TAG_NUT_FREE = "Nut Free";
    public static final String TAG_GLUTEN_FREE = "Gluten Free";
    public static final String TAG_DAIRY_FREE = "Dairy Free";

    public static final class MacroTargets {
        public final double calories;
        public final double protein;
        public final double carbs;
        public final double fats;
        public final double fiber;

        public MacroTargets(double calories, double protein, double carbs, double fats, double fiber) {
            this.calories = Math.max(1.0, calories);
            this.protein = Math.max(1.0, protein);
            this.carbs = Math.max(1.0, carbs);
            this.fats = Math.max(1.0, fats);
            this.fiber = Math.max(1.0, fiber);
        }
    }

    public static final class UsageEstimate {
        public final double oilTeaspoons;
        public final double gheeTeaspoons;
        public final double saltTeaspoons;

        public UsageEstimate(double oilTeaspoons, double gheeTeaspoons, double saltTeaspoons) {
            this.oilTeaspoons = oilTeaspoons;
            this.gheeTeaspoons = gheeTeaspoons;
            this.saltTeaspoons = saltTeaspoons;
        }
    }

    public static final class DietaryAudit {
        public final String tag;
        public final boolean passed;
        public final String reason;

        public DietaryAudit(String tag, boolean passed, String reason) {
            this.tag = tag;
            this.passed = passed;
            this.reason = reason;
        }
    }

    public static final class PortionMacros {
        public final double calories;
        public final double protein;
        public final double carbs;
        public final double fats;
        public final double fiber;

        public PortionMacros(double calories, double protein, double carbs, double fats, double fiber) {
            this.calories = calories;
            this.protein = protein;
            this.carbs = carbs;
            this.fats = fats;
            this.fiber = fiber;
        }
    }

    public static final class BulkComparison {
        public final String winnerLabel;
        public final double unitPriceAPer100g;
        public final double unitPriceBPer100g;
        public final double percentSaved;

        public BulkComparison(String winnerLabel, double unitPriceAPer100g,
                              double unitPriceBPer100g, double percentSaved) {
            this.winnerLabel = winnerLabel;
            this.unitPriceAPer100g = unitPriceAPer100g;
            this.unitPriceBPer100g = unitPriceBPer100g;
            this.percentSaved = percentSaved;
        }
    }

    public static final class ShortcutSpec {
        public final String id;
        public final String shortLabel;
        public final String targetAction;

        public ShortcutSpec(String id, String shortLabel, String targetAction) {
            this.id = id;
            this.shortLabel = shortLabel;
            this.targetAction = targetAction;
        }
    }

    private WellnessNutritionAndGroceryUtil() {
    }

    /** Evaluates percentage adherence of daily average intake against user macro targets. */
    public static String evaluateWeeklyAdherence(MacroTargets actualAvg, MacroTargets target) {
        if (actualAvg == null || target == null) return "";
        return String.format(Locale.ROOT,
                "Cal: %.0f%% | Protein: %.0f%% | Carbs: %.0f%% | Fats: %.0f%% | Fiber: %.0f%%",
                (actualAvg.calories / target.calories) * 100.0,
                (actualAvg.protein / target.protein) * 100.0,
                (actualAvg.carbs / target.carbs) * 100.0,
                (actualAvg.fats / target.fats) * 100.0,
                (actualAvg.fiber / target.fiber) * 100.0);
    }

    /** Suggests balanced plate additions when a dish leans heavily toward starch or low protein. */
    public static String suggestPlateBalance(RecipeEntity recipe) {
        if (recipe == null) return "Pair with fresh salad or curd.";
        String ing = nonNull(recipe.getIngredients()).toLowerCase(Locale.ROOT);
        double protein = parseNum(recipe.getProtein());
        double carbs = parseNum(recipe.getCarbs());
        boolean hasVeg = containsAny(ing, "spinach", "palak", "tomato", "broccoli", "cucumber",
                "carrot", "beans", "bhindi", "cabbage", "salad", "methi");
        if (carbs >= 45.0 && protein < 15.0) {
            return "Carb heavy dish. Pair with curd, raita, dal, sprouts, or paneer.";
        }
        if (!hasVeg) {
            return "Low visible greens. Add a cucumber tomato salad or sauteed greens.";
        }
        return "Balanced plate profile looks good.";
    }

    /** Estimates weekly oil, ghee, and salt teaspoon usage from planned recipes. */
    public static UsageEstimate estimateOilGheeSaltTeaspoons(List<RecipeEntity> recipes) {
        double oil = 0.0, ghee = 0.0, salt = 0.0;
        if (recipes != null) {
            for (RecipeEntity r : recipes) {
                if (r == null || r.getIngredients() == null) continue;
                for (String line : r.getIngredients().split("\n")) {
                    String lower = line.toLowerCase(Locale.ROOT);
                    if (lower.contains("oil")) oil += lower.contains("tbsp") ? 3.0 : 1.0;
                    if (lower.contains("ghee")) ghee += lower.contains("tbsp") ? 3.0 : 1.0;
                    if (lower.contains("salt")) salt += lower.contains("tsp") ? 1.0 : 0.5;
                }
            }
        }
        return new UsageEstimate(oil, ghee, salt);
    }

    /** Audits a recipe against a dietary constraint and explains why it passed or failed. */
    public static DietaryAudit auditDietaryTag(RecipeEntity recipe, String tag) {
        if (recipe == null || tag == null) return new DietaryAudit("", false, "Missing recipe data.");
        String norm = tag.trim().toLowerCase(Locale.ROOT);
        String text = (nonNull(recipe.getName()) + " " + nonNull(recipe.getIngredients())).toLowerCase(Locale.ROOT);
        if (norm.contains("jain")) {
            String blocker = firstMatch(text, "onion", "garlic", "potato", "carrot", "beetroot", "radish", "egg", "chicken", "fish", "mutton");
            return blocker == null
                    ? new DietaryAudit(TAG_JAIN, true, "No root vegetables, onion, garlic, or meat detected.")
                    : new DietaryAudit(TAG_JAIN, false, "Blocked by: " + blocker);
        }
        if (norm.contains("sattvic")) {
            String blocker = firstMatch(text, "onion", "garlic", "egg", "chicken", "fish", "mutton");
            return blocker == null
                    ? new DietaryAudit(TAG_SATTVIC, true, "No onion, garlic, or meat detected.")
                    : new DietaryAudit(TAG_SATTVIC, false, "Blocked by: " + blocker);
        }
        if (norm.contains("vegan")) {
            String blocker = firstMatch(text, "paneer", "milk", "curd", "yogurt", "ghee", "butter", "cream", "cheese", "egg", "chicken", "fish", "honey");
            return blocker == null
                    ? new DietaryAudit(TAG_VEGAN, true, "No dairy, egg, honey, or meat detected.")
                    : new DietaryAudit(TAG_VEGAN, false, "Blocked by: " + blocker);
        }
        if (norm.contains("nut")) {
            String blocker = firstMatch(text, "peanut", "almond", "cashew", "walnut", "pistachio", "badam", "kaju");
            return blocker == null
                    ? new DietaryAudit(TAG_NUT_FREE, true, "No common tree nuts or peanuts detected.")
                    : new DietaryAudit(TAG_NUT_FREE, false, "Blocked by: " + blocker);
        }
        if (norm.contains("gluten")) {
            String blocker = firstMatch(text, "wheat", "atta", "maida", "bread", "pasta", "roti", "semolina", "sooji", "rava", "barley");
            return blocker == null
                    ? new DietaryAudit(TAG_GLUTEN_FREE, true, "No common wheat or gluten grains detected.")
                    : new DietaryAudit(TAG_GLUTEN_FREE, false, "Blocked by: " + blocker);
        }
        if (norm.contains("dairy")) {
            String blocker = firstMatch(text, "paneer", "milk", "curd", "yogurt", "ghee", "butter", "cream", "cheese");
            return blocker == null
                    ? new DietaryAudit(TAG_DAIRY_FREE, true, "No common dairy ingredients detected.")
                    : new DietaryAudit(TAG_DAIRY_FREE, false, "Blocked by: " + blocker);
        }
        if (norm.contains("keto")) {
            double carbs = parseNum(recipe.getCarbs());
            if (carbs > 0 && carbs <= 15.0) {
                return new DietaryAudit(TAG_KETO, true, "Carbs under 15g per serving.");
            }
            String blocker = firstMatch(text, "rice", "potato", "sugar", "wheat", "bread", "pasta", "jaggery");
            if (carbs > 15.0) return new DietaryAudit(TAG_KETO, false, "Carbs exceed 15g per serving.");
            return blocker == null
                    ? new DietaryAudit(TAG_KETO, true, "No obvious high carb staples detected.")
                    : new DietaryAudit(TAG_KETO, false, "High carb ingredient: " + blocker);
        }
        if (norm.contains("diabetic")) {
            String blocker = firstMatch(text, "sugar", "jaggery", "maida", "syrup", "condensed milk");
            return blocker == null
                    ? new DietaryAudit(TAG_DIABETIC, true, "No refined sugar, jaggery, or maida detected.")
                    : new DietaryAudit(TAG_DIABETIC, false, "Limit or swap: " + blocker);
        }
        return new DietaryAudit(tag, true, "No conflicting ingredients found.");
    }

    public static int incrementWaterGlasses(Context context) {
        int next = getWaterGlasses(context) + 1;
        context.getSharedPreferences(PREFS_WELLNESS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_WATER_GLASSES, next).apply();
        return next;
    }

    public static int getWaterGlasses(Context context) {
        if (context == null) return 0;
        return context.getSharedPreferences(PREFS_WELLNESS, Context.MODE_PRIVATE)
                .getInt(KEY_WATER_GLASSES, 0);
    }

    public static void resetWaterGlasses(Context context) {
        if (context == null) return;
        context.getSharedPreferences(PREFS_WELLNESS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_WATER_GLASSES, 0).apply();
    }

    public static List<String> getFastingReminderSchedule() {
        return Collections.unmodifiableList(Arrays.asList(
                "Ekadashi: light fruit and sabudana prep reminder",
                "Navratri: vrat flour and sendha namak check",
                "Hydration: steady water intake check every 2 hours"
        ));
    }

    public static PortionMacros scaleMacrosForPortion(RecipeEntity recipe, double portionMultiplier) {
        if (recipe == null) return new PortionMacros(0, 0, 0, 0, 0);
        double m = Math.max(0.1, portionMultiplier);
        return new PortionMacros(
                parseNum(recipe.getCalories()) * m,
                parseNum(recipe.getProtein()) * m,
                parseNum(recipe.getCarbs()) * m,
                parseNum(recipe.getFats()) * m,
                parseNum(recipe.getFiber()) * m);
    }

    /** Formats top unchecked grocery items for a compact home screen checklist widget. */
    public static String formatWidgetChecklistSummary(List<GroceryItemEntity> items, int maxLines) {
        int limit = Math.max(1, maxLines);
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        if (items != null) {
            for (GroceryItemEntity g : items) {
                if (g == null || g.isPurchased() || g.getName() == null) continue;
                if (shown >= limit) break;
                if (sb.length() > 0) sb.append('\n');
                sb.append("[ ] ").append(g.getName().trim());
                shown++;
            }
        }
        return shown == 0 ? "All grocery items checked." : sb.toString();
    }

    public static void saveBarcodeEntry(Context context, String eanCode, String itemName) {
        if (context == null || eanCode == null || eanCode.trim().isEmpty()) return;
        context.getSharedPreferences(PREFS_BARCODES, Context.MODE_PRIVATE)
                .edit().putString(eanCode.trim(), itemName == null ? "" : itemName.trim()).apply();
    }

    public static String lookupBarcodeEntry(Context context, String eanCode) {
        if (context == null || eanCode == null || eanCode.trim().isEmpty()) return "";
        return context.getSharedPreferences(PREFS_BARCODES, Context.MODE_PRIVATE)
                .getString(eanCode.trim(), "");
    }

    /** Splits grocery items into practical local shop buckets. */
    public static Map<String, List<GroceryItemEntity>> splitGroceryByShop(List<GroceryItemEntity> items) {
        Map<String, List<GroceryItemEntity>> shops = new LinkedHashMap<>();
        shops.put("Sabzi Mandi", new ArrayList<>());
        shops.put("Dairy", new ArrayList<>());
        shops.put("Kirana", new ArrayList<>());
        shops.put("Bakery", new ArrayList<>());
        shops.put("Other", new ArrayList<>());
        if (items == null) return shops;
        for (GroceryItemEntity g : items) {
            if (g == null || g.getName() == null) continue;
            String lower = g.getName().toLowerCase(Locale.ROOT);
            if (containsAny(lower, "tomato", "onion", "potato", "spinach", "palak", "coriander", "chili", "lemon", "apple", "banana", "carrot")) {
                shops.get("Sabzi Mandi").add(g);
            } else if (containsAny(lower, "milk", "paneer", "curd", "yogurt", "ghee", "butter", "cheese", "cream")) {
                shops.get("Dairy").add(g);
            } else if (containsAny(lower, "rice", "dal", "atta", "flour", "oil", "salt", "sugar", "spice", "masala", "turmeric", "cumin")) {
                shops.get("Kirana").add(g);
            } else if (containsAny(lower, "bread", "bun", "pav", "cake", "rusk")) {
                shops.get("Bakery").add(g);
            } else {
                shops.get("Other").add(g);
            }
        }
        return shops;
    }

    public static void recordStaplePrice(Context context, String stapleName, double price) {
        if (context == null || stapleName == null || stapleName.trim().isEmpty() || price <= 0) return;
        String key = stapleName.trim().toLowerCase(Locale.ROOT);
        List<Double> history = getPriceHistory(context, key);
        history.add(price);
        while (history.size() > 12) history.remove(0);
        JSONArray arr = new JSONArray();
        for (Double p : history) arr.put(p);
        context.getSharedPreferences(PREFS_PRICES, Context.MODE_PRIVATE)
                .edit().putString(key, arr.toString()).apply();
    }

    public static List<Double> getPriceHistory(Context context, String stapleName) {
        List<Double> out = new ArrayList<>();
        if (context == null || stapleName == null || stapleName.trim().isEmpty()) return out;
        String key = stapleName.trim().toLowerCase(Locale.ROOT);
        String raw = context.getSharedPreferences(PREFS_PRICES, Context.MODE_PRIVATE)
                .getString(key, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                out.add(arr.optDouble(i, 0.0));
            }
        } catch (Exception e) {
            AppLog.warn(TAG, "Failed decoding staple price history", e);
        }
        return out;
    }

    /** Returns true when the latest price is at least 20 percent higher than the prior average. */
    public static boolean isPriceSpike(List<Double> history) {
        if (history == null || history.size() < 2) return false;
        double latest = history.get(history.size() - 1);
        double sum = 0.0;
        for (int i = 0; i < history.size() - 1; i++) sum += history.get(i);
        double avg = sum / (history.size() - 1);
        return avg > 0 && latest >= avg * 1.20;
    }

    public static List<ShortcutSpec> buildDynamicShortcutSpecs() {
        return Collections.unmodifiableList(Arrays.asList(
                new ShortcutSpec("add_recipe_link", "Add Recipe Link", "ACTION_ADD_LINK"),
                new ShortcutSpec("grocery_list", "Grocery List", "ACTION_OPEN_GROCERY"),
                new ShortcutSpec("tonights_dinner", "Tonight Dinner", "ACTION_OPEN_PLANNER")
        ));
    }

    /** Compares price per 100g across two packet sizes and reports percentage saved. */
    public static BulkComparison compareBulkPrices(
            String labelA, double gramsA, double priceA,
            String labelB, double gramsB, double priceB) {
        double per100A = (gramsA > 0) ? (priceA / gramsA) * 100.0 : Double.MAX_VALUE;
        double per100B = (gramsB > 0) ? (priceB / gramsB) * 100.0 : Double.MAX_VALUE;
        if (per100A <= per100B) {
            double saved = (per100B > 0 && per100B < Double.MAX_VALUE)
                    ? ((per100B - per100A) / per100B) * 100.0 : 0.0;
            return new BulkComparison(labelA, per100A, per100B, Math.max(0.0, saved));
        } else {
            double saved = (per100A > 0 && per100A < Double.MAX_VALUE)
                    ? ((per100A - per100B) / per100A) * 100.0 : 0.0;
            return new BulkComparison(labelB, per100A, per100B, Math.max(0.0, saved));
        }
    }

    private static double parseNum(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0.0;
        try {
            return Double.parseDouble(raw.trim().replaceAll("[^0-9.]", ""));
        } catch (Exception e) {
            return 0.0;
        }
    }

    private static String firstMatch(String text, String... terms) {
        for (String t : terms) {
            if (text.contains(t)) return t;
        }
        return null;
    }

    private static boolean containsAny(String text, String... terms) {
        return firstMatch(text, terms) != null;
    }

    private static String nonNull(String s) { return s == null ? "" : s; }
}
