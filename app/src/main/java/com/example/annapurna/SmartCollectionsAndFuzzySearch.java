// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Provides lightweight typo tolerant fuzzy search (Levenshtein distance) and
 * persisted saved filter presets ("Smart Collections") for the home screen.
 */
public final class SmartCollectionsAndFuzzySearch {

    private static final String TAG = "SmartPresets";
    private static final String PREFS = "smart_filter_presets";
    private static final String KEY_PRESETS = "presets_v1";
    private static final int MAX_PRESETS = 12;

    public static final class SavedPreset {
        public final String name;
        public final String category;
        public final String query;
        public final int sortMode;

        public SavedPreset(String name, String category, String query, int sortMode) {
            this.name = name != null ? name.trim() : "";
            this.category = category != null ? category : RecipeFilterHelper.CATEGORY_ALL;
            this.query = query != null ? query.trim() : "";
            this.sortMode = sortMode;
        }
    }

    private SmartCollectionsAndFuzzySearch() {
    }

    /** True when {@code query} approximately matches any word inside {@code candidate}. */
    public static boolean fuzzyMatches(String candidate, String query) {
        if (candidate == null || query == null) return false;
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return true;
        String c = candidate.toLowerCase(Locale.ROOT);
        if (c.contains(q)) return true;
        if (q.length() < 3) return false;
        int maxDist = q.length() <= 4 ? 1 : 2;
        for (String word : c.split("[^\\p{L}\\p{M}\\p{N}]+")) {
            if (word.isEmpty()) continue;
            if (Math.abs(word.length() - q.length()) > maxDist) continue;
            if (levenshteinDistance(word, q) <= maxDist) return true;
        }
        return false;
    }

    public static int levenshteinDistance(String a, String b) {
        if (a.equals(b)) return 0;
        if (a.isEmpty()) return b.length();
        if (b.isEmpty()) return a.length();
        int[] prev = new int[b.length() + 1];
        int[] curr = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            curr[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[b.length()];
    }

    public static synchronized boolean savePreset(Context context, SavedPreset preset) {
        if (context == null || preset == null || preset.name.isEmpty()) return false;
        List<SavedPreset> presets = loadPresets(context);
        presets.removeIf(p -> p.name.equalsIgnoreCase(preset.name));
        presets.add(0, preset);
        while (presets.size() > MAX_PRESETS) presets.remove(presets.size() - 1);
        persist(context, presets);
        return true;
    }

    public static synchronized List<SavedPreset> loadPresets(Context context) {
        List<SavedPreset> out = new ArrayList<>();
        if (context == null) return out;
        String raw = prefs(context).getString(KEY_PRESETS, "[]");
        try {
            JSONArray arr = new JSONArray(raw == null ? "[]" : raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String name = o.optString("name", "").trim();
                if (name.isEmpty()) continue;
                out.add(new SavedPreset(
                        name,
                        o.optString("category", RecipeFilterHelper.CATEGORY_ALL),
                        o.optString("query", ""),
                        o.optInt("sortMode", RecipeFilterHelper.SORT_NEWEST)));
            }
        } catch (Exception e) {
            AppLog.warn(TAG, "Corrupt saved presets JSON", e);
        }
        return out;
    }

    public static synchronized void deletePreset(Context context, String name) {
        if (context == null || name == null) return;
        List<SavedPreset> presets = loadPresets(context);
        presets.removeIf(p -> p.name.equalsIgnoreCase(name));
        persist(context, presets);
    }

    private static void persist(Context context, List<SavedPreset> presets) {
        JSONArray arr = new JSONArray();
        for (SavedPreset p : presets) {
            try {
                JSONObject o = new JSONObject();
                o.put("name", p.name);
                o.put("category", p.category);
                o.put("query", p.query);
                o.put("sortMode", p.sortMode);
                arr.put(o);
            } catch (Exception e) {
                AppLog.warn(TAG, "Failed encoding preset", e);
            }
        }
        prefs(context).edit().putString(KEY_PRESETS, arr.toString()).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
