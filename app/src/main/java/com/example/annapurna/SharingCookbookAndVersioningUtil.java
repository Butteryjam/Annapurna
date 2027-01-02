// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Compact offline QR recipe encoding, multi recipe family cookbook HTML/PDF
 * builder, lightweight local recipe version history, side by side comparison,
 * and family heirloom story persistence.
 */
public final class SharingCookbookAndVersioningUtil {

    private static final String TAG_QR_RECIPE = "QrRecipe";
    private static final String TAG_VERSION_STORE = "VersionStore";
    private static final String PREFS_VERSIONS = "recipe_version_history";
    private static final String PREFS_STORIES = "recipe_family_stories";
    private static final int MAX_VERSIONS_PER_RECIPE = 10;

    public static final class VersionSnapshot {
        public final long savedAtMillis;
        public final String name;
        public final String ingredients;
        public final String instructions;
        public final String note;

        public VersionSnapshot(long savedAtMillis, String name, String ingredients,
                               String instructions, String note) {
            this.savedAtMillis = savedAtMillis;
            this.name = name != null ? name : "";
            this.ingredients = ingredients != null ? ingredients : "";
            this.instructions = instructions != null ? instructions : "";
            this.note = note != null ? note : "";
        }
    }

    private SharingCookbookAndVersioningUtil() {
    }

    /** Encodes a single recipe into compact JSON suitable for offline QR code sharing. */
    public static String encodeCompactQrPayload(RecipeEntity recipe) {
        if (recipe == null) return "";
        try {
            JSONObject obj = new JSONObject();
            obj.put("n", nonNull(recipe.getName()));
            obj.put("c", nonNull(recipe.getCategory()));
            obj.put("s", recipe.getServings());
            obj.put("p", recipe.getPrepTimeMinutes());
            obj.put("k", recipe.getCookTimeMinutes());
            obj.put("i", nonNull(recipe.getIngredients()));
            obj.put("m", nonNull(recipe.getInstructions()));
            return obj.toString();
        } catch (Exception e) {
            AppLog.warn(TAG_QR_RECIPE, "Failed encoding compact recipe payload", e);
            return "";
        }
    }

    public static RecipeEntity decodeCompactQrPayload(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            JSONObject obj = new JSONObject(json);
            String name = obj.optString("n", "").trim();
            if (name.isEmpty()) return null;
            RecipeEntity recipe = new RecipeEntity(name, "Shared", obj.optString("c", "Main Course"), "");
            recipe.setServings(obj.optInt("s", 2));
            recipe.setPrepTimeMinutes(obj.optInt("p", 0));
            recipe.setCookTimeMinutes(obj.optInt("k", 0));
            recipe.setIngredients(obj.optString("i", ""));
            recipe.setInstructions(obj.optString("m", ""));
            return recipe;
        } catch (Exception e) {
            AppLog.warn(TAG_QR_RECIPE, "Failed decoding compact recipe payload", e);
            return null;
        }
    }

    /** Builds a printable multi recipe HTML family cookbook with cover and table of contents. */
    public static String buildCookbookHtml(String bookTitle, String dedication, List<RecipeEntity> recipes) {
        StringBuilder sb = new StringBuilder();
        sb.append("<html><head><meta charset=\"UTF-8\"><style>")
                .append("body{font-family:sans-serif;padding:28px;color:#1c1b1f;}")
                .append(".cover{page-break-after:always;text-align:center;padding-top:120px;}")
                .append(".recipe{page-break-before:always;}")
                .append("h1{font-size:30px;}h2{font-size:20px;border-bottom:1px solid #ddd;}")
                .append("</style></head><body><div class=\"cover\">")
                .append("<h1>").append(escapeHtml(nonEmpty(bookTitle, "Family Cookbook"))).append("</h1>")
                .append("<p>").append(escapeHtml(nonEmpty(dedication, ""))).append("</p></div>");
        sb.append("<h2>Table of Contents</h2><ol>");
        if (recipes != null) {
            for (RecipeEntity r : recipes) {
                if (r != null) sb.append("<li>").append(escapeHtml(nonNull(r.getName()))).append("</li>");
            }
        }
        sb.append("</ol>");
        if (recipes != null) {
            for (RecipeEntity r : recipes) {
                if (r == null) continue;
                sb.append("<div class=\"recipe\">")
                        .append(RecipePrintHelper.buildPrintableHtml(r, r.getServings()))
                        .append("</div>");
            }
        }
        sb.append("</body></html>");
        return sb.toString();
    }

    /** Summarizes key differences between two saved recipes side by side. */
    public static String compareRecipes(RecipeEntity a, RecipeEntity b) {
        if (a == null || b == null) return "";
        int timeA = a.getPrepTimeMinutes() + a.getCookTimeMinutes();
        int timeB = b.getPrepTimeMinutes() + b.getCookTimeMinutes();
        int ingA = RecipeScalerUtil.parseIngredientLines(a.getIngredients()).size();
        int ingB = RecipeScalerUtil.parseIngredientLines(b.getIngredients()).size();
        return String.format(Locale.ROOT,
                "%s vs %s\nTime: %dm vs %dm\nIngredients: %d vs %d\nCalories: %s vs %s",
                nonEmpty(a.getName(), "A"), nonEmpty(b.getName(), "B"),
                timeA, timeB, ingA, ingB,
                nonEmpty(a.getCalories(), "n/a"), nonEmpty(b.getCalories(), "n/a"));
    }

    public static void saveVersionSnapshot(Context context, int recipeId, VersionSnapshot snapshot) {
        if (context == null || recipeId <= 0 || snapshot == null) return;
        List<VersionSnapshot> list = listVersionSnapshots(context, recipeId);
        list.add(0, snapshot);
        while (list.size() > MAX_VERSIONS_PER_RECIPE) list.remove(list.size() - 1);
        JSONArray arr = new JSONArray();
        for (VersionSnapshot v : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("ts", v.savedAtMillis);
                o.put("name", v.name);
                o.put("ing", v.ingredients);
                o.put("inst", v.instructions);
                o.put("note", v.note);
                arr.put(o);
            } catch (Exception e) {
                AppLog.warn(TAG_VERSION_STORE, "Failed encoding version", e);
            }
        }
        context.getSharedPreferences(PREFS_VERSIONS, Context.MODE_PRIVATE)
                .edit().putString("v_" + recipeId, arr.toString()).apply();
    }

    public static List<VersionSnapshot> listVersionSnapshots(Context context, int recipeId) {
        List<VersionSnapshot> out = new ArrayList<>();
        if (context == null || recipeId <= 0) return out;
        String raw = context.getSharedPreferences(PREFS_VERSIONS, Context.MODE_PRIVATE)
                .getString("v_" + recipeId, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                out.add(new VersionSnapshot(
                        o.optLong("ts", 0L),
                        o.optString("name", ""),
                        o.optString("ing", ""),
                        o.optString("inst", ""),
                        o.optString("note", "")));
            }
        } catch (Exception e) {
            AppLog.warn(TAG_VERSION_STORE, "Failed decoding version list", e);
        }
        return out;
    }

    public static void saveFamilyStory(Context context, int recipeId, String story) {
        if (context == null || recipeId <= 0) return;
        context.getSharedPreferences(PREFS_STORIES, Context.MODE_PRIVATE)
                .edit().putString("s_" + recipeId, story == null ? "" : story.trim()).apply();
    }

    public static String getFamilyStory(Context context, int recipeId) {
        if (context == null || recipeId <= 0) return "";
        return context.getSharedPreferences(PREFS_STORIES, Context.MODE_PRIVATE)
                .getString("s_" + recipeId, "");
    }

    private static String nonNull(String s) { return s == null ? "" : s; }
    private static String nonEmpty(String s, String fb) { return (s == null || s.trim().isEmpty()) ? fb : s.trim(); }
    private static String escapeHtml(String raw) {
        return raw.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
