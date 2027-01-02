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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline stove craft, kitchen rescue, smart pantry memory, exclusion search,
 * WhatsApp message recipe parsing, and CSV export helpers.
 */
public final class CookingCraftAndPantryUtil {

    private static final String TAG = "CraftStash";
    private static final String PREFS_CRAFT = "cooking_craft_pantry_ext";
    private static final String KEY_SPEND_PREFIX = "spend_";
    private static final String KEY_FREEZER = "freezer_stash_v1";
    private static final String KEY_OPENED_JARS = "opened_jars_v1";

    public static final List<String> OIL_SMOKE_POINTS = Collections.unmodifiableList(Arrays.asList(
            "Ghee (clarified butter): 250 C (482 F)",
            "Refined groundnut oil: 230 C (446 F)",
            "Mustard oil (kachhi ghani): 250 C (482 F)",
            "Extra virgin olive oil: 190 C (374 F)",
            "Unrefined coconut oil: 175 C (347 F)",
            "Unsalted butter: 150 C (302 F)"
    ));

    public static final List<String> SUGAR_STAGES = Collections.unmodifiableList(Arrays.asList(
            "One string syrup (ek taar): 105 C",
            "Two string syrup (do taar): 110 C",
            "Soft ball (fudge / ladoo): 115 C",
            "Firm ball (chikki / caramel): 118 C",
            "Hard crack (brittle): 150 C"
    ));

    private static final Map<String, String> PANTRY_CANONICAL_ALIASES = new LinkedHashMap<>();
    private static final Map<String, String> STORAGE_TIPS = new LinkedHashMap<>();
    private static final Map<String, List<String>> FLAVOR_RESCUE = new LinkedHashMap<>();

    static {
        PANTRY_CANONICAL_ALIASES.put("dhaniya", "coriander");
        PANTRY_CANONICAL_ALIASES.put("cilantro", "coriander");
        PANTRY_CANONICAL_ALIASES.put("dahi", "curd");
        PANTRY_CANONICAL_ALIASES.put("yogurt", "curd");
        PANTRY_CANONICAL_ALIASES.put("besan", "gram flour");
        PANTRY_CANONICAL_ALIASES.put("atta", "whole wheat flour");
        PANTRY_CANONICAL_ALIASES.put("gur", "jaggery");
        PANTRY_CANONICAL_ALIASES.put("jeera", "cumin");
        PANTRY_CANONICAL_ALIASES.put("haldi", "turmeric");
        PANTRY_CANONICAL_ALIASES.put("baingan", "brinjal");
        PANTRY_CANONICAL_ALIASES.put("eggplant", "brinjal");

        STORAGE_TIPS.put("coriander", "Trim stems, wrap loosely in a dry paper towel inside an airtight box in the fridge.");
        STORAGE_TIPS.put("onion", "Store in a cool, dark, ventilated basket away from potatoes.");
        STORAGE_TIPS.put("potato", "Keep in a dark breathable basket outside the fridge so starch stays stable.");
        STORAGE_TIPS.put("tomato", "Store stem side down on the counter until ripe, then refrigerate briefly.");
        STORAGE_TIPS.put("ginger", "Unpeeled ginger keeps fresh in the crisper inside a zip bag with dry tissue.");
        STORAGE_TIPS.put("lemon", "Seal in an airtight jar or bag in the fridge to stay juicy for weeks.");
        STORAGE_TIPS.put("spinach", "Wrap unwashed leaves in a cotton cloth or paper towel in the crisper.");

        FLAVOR_RESCUE.put("salty", Arrays.asList(
                "Drop a peeled halved raw potato into curry for 10 mins to absorb salt.",
                "Dilute with warm water, unsalted tomato puree, or cooked dal.",
                "Add a spoon of curd, fresh cream, or a squeeze of lime to balance perception."
        ));
        FLAVOR_RESCUE.put("spicy", Arrays.asList(
                "Stir in curd, malai, coconut milk, or a knob of ghee to mellow heat.",
                "Add a pinch of jaggery or sugar and a splash of lemon juice.",
                "Pair alongside plain rice, raita, or cucumber salad."
        ));
        FLAVOR_RESCUE.put("sour", Arrays.asList(
                "Balance tartness with a pinch of sugar or jaggery.",
                "Round out sharpness with butter, cream, or cashew paste."
        ));
        FLAVOR_RESCUE.put("thin", Arrays.asList(
                "Simmer uncovered on medium flame to reduce naturally.",
                "Stir in roasted besan slurry, boiled mashed potato, or cashew paste."
        ));
        FLAVOR_RESCUE.put("burnt", Arrays.asList(
                "Transfer only the top layer to a fresh pot without scraping the scorched base.",
                "Add a tiny pinch of cinnamon, nutmeg, or fresh cream to lift aroma."
        ));
    }

    public static final class StashEntry {
        public final String name;
        public final long storedAtMillis;
        public final int bestWithinDays;

        public StashEntry(String name, long storedAtMillis, int bestWithinDays) {
            this.name = name != null ? name.trim() : "";
            this.storedAtMillis = storedAtMillis;
            this.bestWithinDays = Math.max(1, bestWithinDays);
        }
    }

    private CookingCraftAndPantryUtil() {
    }

    /** Computes batter scaling multiplier between baking tins by surface area ratio. */
    public static double computePanScaleFactor(
            String fromShape, double fromDim1, double fromDim2,
            String toShape, double toDim1, double toDim2) {
        double areaFrom = panArea(fromShape, fromDim1, fromDim2);
        double areaTo = panArea(toShape, toDim1, toDim2);
        if (areaFrom <= 0.0 || areaTo <= 0.0) return 1.0;
        return areaTo / areaFrom;
    }

    private static double panArea(String shape, double dim1, double dim2) {
        if (shape == null || dim1 <= 0.0) return 0.0;
        String s = shape.trim().toLowerCase(Locale.ROOT);
        if ("round".equals(s)) {
            double r = dim1 / 2.0;
            return Math.PI * r * r;
        }
        if ("square".equals(s)) return dim1 * dim1;
        return dim1 * Math.max(0.0, dim2);
    }

    public static List<String> getAltitudeHumidityHints(int altitudeMeters, boolean highHumidity) {
        List<String> hints = new ArrayList<>();
        if (altitudeMeters >= 1500) {
            hints.add("High altitude: water boils lower, so add 10 to 20 percent extra simmer or pressure time.");
            hints.add("High altitude baking: reduce baking powder slightly and add 1 to 2 tbsp extra liquid.");
        }
        if (highHumidity) {
            hints.add("High humidity: flour absorbs moisture, so add water slowly while kneading dough.");
            hints.add("High humidity: batter ferments faster, so check idli or dosa batter earlier.");
        }
        return hints;
    }

    public static List<String> findFlavorRescueTips(String issueKeyword) {
        if (issueKeyword == null || issueKeyword.trim().isEmpty()) return Collections.emptyList();
        String lower = issueKeyword.trim().toLowerCase(Locale.ROOT);
        for (Map.Entry<String, List<String>> e : FLAVOR_RESCUE.entrySet()) {
            if (lower.contains(e.getKey())) return new ArrayList<>(e.getValue());
        }
        return Collections.emptyList();
    }

    /** Returns a gentle warning when multiplying recipes 1.75x or more. */
    public static String buildSpiceScalingWarning(double scaleFactor) {
        if (scaleFactor < 1.75) return "";
        return "Scaling up sharply: start with roughly 1.5x salt, chili, baking soda, and whole cloves, then adjust to taste.";
    }

    public static List<String> extractGarnishChecklist(String ingredients) {
        List<String> cues = new ArrayList<>();
        if (ingredients == null) return cues;
        String lower = ingredients.toLowerCase(Locale.ROOT);
        if (lower.contains("coriander") || lower.contains("dhaniya")) cues.add("Fresh chopped coriander");
        if (lower.contains("kasuri methi")) cues.add("Crushed kasuri methi");
        if (lower.contains("lemon") || lower.contains("lime")) cues.add("Fresh lime wedge or juice");
        if (lower.contains("ginger")) cues.add("Ginger juliennes");
        if (lower.contains("ghee")) cues.add("Warm ghee drizzle");
        if (lower.contains("cream") || lower.contains("malai")) cues.add("Light cream swirl");
        return cues;
    }

    public static String getStorageTip(String ingredient) {
        if (ingredient == null || ingredient.trim().isEmpty()) return "";
        String lower = ingredient.trim().toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> e : STORAGE_TIPS.entrySet()) {
            if (lower.contains(e.getKey())) return e.getValue();
        }
        return "Store in a cool, dry airtight container away from direct sunlight.";
    }

    /** Normalizes common English and Hindi pantry synonyms to detect duplicates. */
    public static String canonicalPantryKey(String name) {
        if (name == null) return "";
        String lower = name.trim().toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> e : PANTRY_CANONICAL_ALIASES.entrySet()) {
            if (lower.contains(e.getKey()) || lower.contains(e.getValue())) return e.getValue();
        }
        return lower;
    }

    public static Map<String, List<PantryItemEntity>> findPantryDuplicateGroups(List<PantryItemEntity> items) {
        Map<String, List<PantryItemEntity>> buckets = new LinkedHashMap<>();
        if (items != null) {
            for (PantryItemEntity p : items) {
                if (p == null || p.getName() == null) continue;
                String key = canonicalPantryKey(p.getName());
                if (key.isEmpty()) continue;
                buckets.computeIfAbsent(key, k -> new ArrayList<>()).add(p);
            }
        }
        Map<String, List<PantryItemEntity>> dupes = new LinkedHashMap<>();
        for (Map.Entry<String, List<PantryItemEntity>> e : buckets.entrySet()) {
            if (e.getValue().size() >= 2) dupes.put(e.getKey(), e.getValue());
        }
        return dupes;
    }

    public static void addMonthlySpend(Context context, String yearMonthKey, double amount) {
        if (context == null || yearMonthKey == null || amount <= 0) return;
        float updated = (float) (getMonthlySpend(context, yearMonthKey) + amount);
        context.getSharedPreferences(PREFS_CRAFT, Context.MODE_PRIVATE)
                .edit().putFloat(KEY_SPEND_PREFIX + yearMonthKey.trim(), updated).apply();
    }

    public static double getMonthlySpend(Context context, String yearMonthKey) {
        if (context == null || yearMonthKey == null) return 0.0;
        return context.getSharedPreferences(PREFS_CRAFT, Context.MODE_PRIVATE)
                .getFloat(KEY_SPEND_PREFIX + yearMonthKey.trim(), 0f);
    }

    public static void addFreezerEntry(Context context, StashEntry entry) {
        addStashEntry(context, KEY_FREEZER, entry);
    }

    public static List<StashEntry> listFreezerEntries(Context context) {
        return listStashEntries(context, KEY_FREEZER);
    }

    public static void addOpenedJar(Context context, StashEntry entry) {
        addStashEntry(context, KEY_OPENED_JARS, entry);
    }

    public static List<StashEntry> listOpenedJars(Context context) {
        return listStashEntries(context, KEY_OPENED_JARS);
    }

    private static void addStashEntry(Context context, String key, StashEntry entry) {
        if (context == null || entry == null || entry.name.isEmpty()) return;
        List<StashEntry> list = listStashEntries(context, key);
        list.add(0, entry);
        JSONArray arr = new JSONArray();
        for (StashEntry e : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("name", e.name);
                o.put("ts", e.storedAtMillis);
                o.put("days", e.bestWithinDays);
                arr.put(o);
            } catch (Exception ex) {
                AppLog.warn(TAG, "Failed encoding stash entry", ex);
            }
        }
        context.getSharedPreferences(PREFS_CRAFT, Context.MODE_PRIVATE)
                .edit().putString(key, arr.toString()).apply();
    }

    private static List<StashEntry> listStashEntries(Context context, String key) {
        List<StashEntry> out = new ArrayList<>();
        if (context == null) return out;
        String raw = context.getSharedPreferences(PREFS_CRAFT, Context.MODE_PRIVATE)
                .getString(key, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String name = o.optString("name", "").trim();
                if (!name.isEmpty()) {
                    out.add(new StashEntry(name, o.optLong("ts", 0L), o.optInt("days", 14)));
                }
            }
        } catch (Exception ex) {
            AppLog.warn(TAG, "Failed decoding stash list", ex);
        }
        return out;
    }

    /**
     * Supports positive search terms plus exclusion terms such as "-onion" or
     * "without peanuts".
     */
    public static boolean matchesExclusionSearch(RecipeEntity recipe, String rawQuery) {
        if (recipe == null) return false;
        if (rawQuery == null || rawQuery.trim().isEmpty()) return true;
        String haystack = (nonNull(recipe.getName()) + " "
                + nonNull(recipe.getIngredients()) + " "
                + nonNull(recipe.getCategory())).toLowerCase(Locale.ROOT);
        String cleaned = rawQuery.trim().toLowerCase(Locale.ROOT)
                .replace("without ", "-");
        for (String token : cleaned.split("\\s+")) {
            if (token.isEmpty()) continue;
            if (token.startsWith("-") && token.length() > 1) {
                if (haystack.contains(token.substring(1))) return false;
            } else {
                if (!haystack.contains(token)) return false;
            }
        }
        return true;
    }

    /** Parses messy pasted WhatsApp family recipe messages straight into fields. */
    public static WebRecipeParserUtil.ParsedWebRecipe parseWhatsAppRecipeText(String rawMessage) {
        WebRecipeParserUtil.ParsedWebRecipe out = new WebRecipeParserUtil.ParsedWebRecipe();
        if (rawMessage == null || rawMessage.trim().isEmpty()) return out;
        OcrTextExtractorUtil.ParsedOcrRecipe ocr = OcrTextExtractorUtil.parseScannedText(rawMessage);
        out.name = ocr.getTitle();
        out.ingredients = ocr.getJoinedIngredients();
        out.instructions = ocr.getJoinedInstructions();
        out.hasRichDetails = !out.ingredients.isEmpty() || !out.instructions.isEmpty();
        return out;
    }

    // Grocery quantities are free text. Only separate recognizable amounts at either edge.
    private static final Pattern GROCERY_AMOUNT = Pattern.compile(
            "(?<!\\S)(?:\\d{1,9}(?:[./]\\d{1,9})?|[¼½¾])\\s{0,3}"
                    + "(?:kg|g|mg|ml|l|cups?|tbsp|tsp|pcs?|packs?|bunch(?:es)?|dozen)(?!\\S)",
            Pattern.CASE_INSENSITIVE);

    public static String toGroceryCsv(List<GroceryItemEntity> items) {
        StringBuilder sb = new StringBuilder("Item Name,Quantity,Category,Purchased\r\n");
        if (items != null) {
            for (GroceryItemEntity g : items) {
                if (g == null) continue;
                String name = nonNull(g.getName()).trim();
                String quantity = "";
                Matcher amount = GROCERY_AMOUNT.matcher(name);
                if (amount.find() && (amount.start() == 0 || amount.end() == name.length())
                        && !amount.group().equals(name)) {
                    quantity = amount.group();
                    name = (name.substring(0, amount.start()) + name.substring(amount.end())).trim();
                }
                String category = GroceryGroupingHelper.classifyAisleCategory(name);
                // Quoting alone does not stop spreadsheets from evaluating formulas.
                if (!name.isEmpty() && "=+-@".indexOf(name.charAt(0)) >= 0) {
                    name = "'" + name;
                }
                sb.append(csvCell(name)).append(',')
                        .append(csvCell(quantity)).append(',')
                        .append(csvCell(category)).append(',')
                        .append(g.isPurchased()).append("\r\n");
            }
        }
        return sb.toString();
    }

    public static String toPantryCsv(List<PantryItemEntity> items) {
        StringBuilder sb = new StringBuilder("Name,Quantity,Available\n");
        if (items != null) {
            for (PantryItemEntity p : items) {
                if (p == null) continue;
                sb.append(csvCell(p.getName())).append(',')
                        .append(csvCell(p.getQuantity())).append(',')
                        .append(p.isAvailable()).append('\n');
            }
        }
        return sb.toString();
    }

    private static String csvCell(String raw) {
        String s = nonNull(raw).replace("\"", "\"\"");
        return "\"" + s + "\"";
    }

    private static String nonNull(String s) { return s == null ? "" : s; }
}
