// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure, testable helpers for step timers, multi timer tracking, kitchen
 * fraction formatting, allergen detection, per recipe serving memory, and
 * cooking session ingredient checkbox persistence.
 */
public final class KitchenFeatureHelpers {

    private static final String TAG = "CheckedIngredients";
    private static final String PREFS_SERVINGS = "recipe_serving_memory";
    private static final String PREFS_CHECKS = "recipe_checked_ingredients";
    private static final Pattern STEP_DURATION_PATTERN = Pattern.compile(
            "(?i)\\b(?:(\\d{1,2})\\s*(?:hrs?|hours?)\\s*)?(?:(\\d{1,3})\\s*(?:mins?|minutes?))\\b|\\b(\\d{1,2})\\s*(?:hrs?|hours?)\\b");
    private static final Pattern EGGLESS_PATTERN = Pattern.compile("(?i)\\b(?:eggless|egg\\s*free|no\\s+egg|vegan\\s+egg)\\b");

    private KitchenFeatureHelpers() {
    }

    /** Extracts distinct step timer durations in minutes from one instruction step. */
    public static List<Integer> parseStepTimersMinutes(String stepText) {
        Set<Integer> unique = new LinkedHashSet<>();
        if (stepText == null || stepText.trim().isEmpty()) return new ArrayList<>();
        String norm = ExtractionAccuracyUtil.normalizeIndicDigits(stepText);
        Matcher m = STEP_DURATION_PATTERN.matcher(norm);
        while (m.find() && unique.size() < 4) {
            int mins = 0;
            if (m.group(1) != null) mins += safeInt(m.group(1)) * 60;
            if (m.group(2) != null) mins += safeInt(m.group(2));
            if (m.group(3) != null) mins += safeInt(m.group(3)) * 60;
            if (mins > 0 && mins <= 720) unique.add(mins);
        }
        return new ArrayList<>(unique);
    }

    /** Converts decimals like {@code 1.3333} or {@code 0.5} into readable kitchen fractions. */
    public static String formatKitchenFraction(double value) {
        if (value <= 0.0 || Double.isNaN(value) || Double.isInfinite(value)) return "0";
        int whole = (int) Math.floor(value + 1e-6);
        double frac = value - whole;
        if (frac < 0.06) return String.valueOf(whole);
        if (frac > 0.94) return String.valueOf(whole + 1);
        int[] nums = {1, 1, 1, 2, 3, 1, 2, 3, 5, 7};
        int[] dens = {8, 4, 3, 5, 8, 2, 3, 4, 6, 8};
        double bestErr = Double.MAX_VALUE;
        String bestFrac = "";
        for (int i = 0; i < nums.length; i++) {
            double target = (double) nums[i] / dens[i];
            double err = Math.abs(frac - target);
            if (err < bestErr) {
                bestErr = err;
                bestFrac = nums[i] + "/" + dens[i];
            }
        }
        if (bestErr > 0.08) {
            return String.format(Locale.ROOT, "%.1f", value).replace(".0", "");
        }
        return whole == 0 ? bestFrac : whole + " " + bestFrac;
    }

    /** Detects common food allergens inside an ingredient block. */
    public static List<String> detectAllergens(String ingredients) {
        if (ingredients == null || ingredients.trim().isEmpty()) return Collections.emptyList();
        String lower = ingredients.toLowerCase(Locale.ROOT);
        Set<String> found = new LinkedHashSet<>();
        if (containsAny(lower, "milk", "paneer", "cheese", "butter", "ghee", "cream", "curd", "dahi", "yogurt", "whey", "malai", "khoya")) {
            found.add("Dairy");
        }
        if (containsAny(lower, "peanut", "groundnut", "moongfali")) {
            found.add("Peanuts");
        }
        if (containsAny(lower, "almond", "badam", "cashew", "kaju", "walnut", "pistachio", "pista", "hazelnut", "pecan")) {
            found.add("Tree Nuts");
        }
        if (containsAny(lower, "wheat", "atta", "maida", "flour", "semolina", "sooji", "rava", "bread", "pasta", "roti", "barley", "rye")) {
            found.add("Gluten");
        }
        if (containsAny(lower, "soy", "soya", "tofu", "edamame", "miso")) {
            found.add("Soy");
        }
        if (containsAny(lower, "sesame", "til", "tahini")) {
            found.add("Sesame");
        }
        boolean hasEggless = EGGLESS_PATTERN.matcher(lower).find();
        if (!hasEggless && Pattern.compile("\\beggs?\\b|\\banda\\b").matcher(lower).find()) {
            found.add("Eggs");
        }
        if (containsAny(lower, "prawn", "shrimp", "crab", "lobster", "mussel", "clam", "oyster")) {
            found.add("Shellfish");
        }
        return new ArrayList<>(found);
    }

    /** Saves preferred serving count per recipe ID. */
    public static void savePreferredServings(Context context, int recipeId, int servings) {
        if (context == null || recipeId <= 0 || servings <= 0) return;
        context.getSharedPreferences(PREFS_SERVINGS, Context.MODE_PRIVATE)
                .edit().putInt("r_" + recipeId, servings).apply();
    }

    public static int getPreferredServings(Context context, int recipeId, int fallback) {
        if (context == null || recipeId <= 0) return fallback;
        int saved = context.getSharedPreferences(PREFS_SERVINGS, Context.MODE_PRIVATE)
                .getInt("r_" + recipeId, 0);
        int value = saved > 0 ? saved : fallback;
        return value > 0 ? Math.max(1, Math.min(50, value)) : value;
    }

    /** Persists checked ingredient indices across rotations and screen locks. */
    public static void saveCheckedIngredients(Context context, int recipeId, Set<Integer> checkedIndices) {
        if (context == null || recipeId <= 0) return;
        JSONArray arr = new JSONArray();
        if (checkedIndices != null) {
            for (Integer idx : checkedIndices) arr.put(idx);
        }
        context.getSharedPreferences(PREFS_CHECKS, Context.MODE_PRIVATE)
                .edit().putString("c_" + recipeId, arr.toString()).apply();
    }

    public static Set<Integer> loadCheckedIngredients(Context context, int recipeId) {
        Set<Integer> out = new HashSet<>();
        if (context == null || recipeId <= 0) return out;
        String raw = context.getSharedPreferences(PREFS_CHECKS, Context.MODE_PRIVATE)
                .getString("c_" + recipeId, "[]");
        try {
            JSONArray arr = new JSONArray(raw == null ? "[]" : raw);
            for (int i = 0; i < arr.length(); i++) {
                out.add(arr.optInt(i, -1));
            }
            out.remove(-1);
        } catch (Exception e) {
            AppLog.warn(TAG, "Failed parsing saved check indices", e);
        }
        return out;
    }

    /** Manages up to {@link #MAX_TIMERS} concurrent labeled cooking timers. */
    public static final class MultiTimerManager {
        public static final int MAX_TIMERS = 3;

        public static final class ActiveTimer {
            public final String id;
            public final String label;
            public final long endAtMillis;
            public final long totalMillis;

            ActiveTimer(String id, String label, long endAtMillis, long totalMillis) {
                this.id = id;
                this.label = label;
                this.endAtMillis = endAtMillis;
                this.totalMillis = totalMillis;
            }

            public long remainingMillis(long nowMillis) {
                return Math.max(0L, endAtMillis - nowMillis);
            }

            public boolean isFinished(long nowMillis) {
                return nowMillis >= endAtMillis;
            }
        }

        private final List<ActiveTimer> timers = new ArrayList<>();

        public boolean startTimer(String id, String label, int durationMinutes, long nowMillis) {
            if (id == null || durationMinutes <= 0) return false;
            cancelTimer(id);
            if (timers.size() >= MAX_TIMERS) return false;
            long totalMs = durationMinutes * 60_000L;
            String safeLabel = (label == null || label.trim().isEmpty()) ? id : label.trim();
            timers.add(new ActiveTimer(id, safeLabel, nowMillis + totalMs, totalMs));
            return true;
        }

        public void cancelTimer(String id) {
            timers.removeIf(t -> t.id.equals(id));
        }

        public List<ActiveTimer> getTimers() {
            return new ArrayList<>(timers);
        }

        public List<ActiveTimer> popFinished(long nowMillis) {
            List<ActiveTimer> done = new ArrayList<>();
            for (ActiveTimer t : timers) {
                if (t.isFinished(nowMillis)) done.add(t);
            }
            timers.removeIf(t -> t.isFinished(nowMillis));
            return done;
        }
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }

    private static int safeInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
