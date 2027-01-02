// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.graphics.ColorMatrix;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Recipe craft and editing helpers: OCR scan contrast color matrix, cooking
 * result photo gallery store, local voice memo metadata store, quick unit
 * insertion chips, near duplicate recipe detector, active vs passive time
 * breakdown, per step appliance sticky notes, and line level visual diff.
 */
public final class RecipeCraftMediaAndDiffUtil {

    private static final String TAG_RESULT_PHOTOS = "ResultPhotos";
    private static final String TAG_VOICE_MEMOS = "VoiceMemos";
    private static final String PREFS_RESULTS = "recipe_result_photos";
    private static final String PREFS_MEMOS = "recipe_voice_memos";
    private static final String PREFS_STEP_NOTES = "recipe_step_appliance_notes";

    public static final List<String> QUICK_UNIT_CHIPS = Collections.unmodifiableList(Arrays.asList(
            "cup", "tbsp", "tsp", "katori", "g", "ml", "pinch", "oz", "clove"
    ));

    public enum DiffKind {
        UNCHANGED,
        ADDED,
        REMOVED
    }

    public static final class DiffLine {
        public final DiffKind kind;
        public final String text;

        public DiffLine(DiffKind kind, String text) {
            this.kind = kind;
            this.text = text != null ? text : "";
        }
    }

    public static final class ResultPhotoEntry {
        public final String pathOrUri;
        public final long takenAtMillis;
        public final String caption;

        public ResultPhotoEntry(String pathOrUri, long takenAtMillis, String caption) {
            this.pathOrUri = pathOrUri != null ? pathOrUri : "";
            this.takenAtMillis = takenAtMillis;
            this.caption = caption != null ? caption : "";
        }
    }

    public static final class VoiceMemoEntry {
        public final String filePath;
        public final long durationMillis;
        public final long recordedAtMillis;
        public final String label;

        public VoiceMemoEntry(String filePath, long durationMillis, long recordedAtMillis, String label) {
            this.filePath = filePath != null ? filePath : "";
            this.durationMillis = Math.max(0L, durationMillis);
            this.recordedAtMillis = recordedAtMillis;
            this.label = label != null ? label : "";
        }
    }

    public static final class TimeBreakdown {
        public final int prepMinutes;
        public final int activeCookMinutes;
        public final int passiveRestMinutes;

        public TimeBreakdown(int prepMinutes, int activeCookMinutes, int passiveRestMinutes) {
            this.prepMinutes = Math.max(0, prepMinutes);
            this.activeCookMinutes = Math.max(0, activeCookMinutes);
            this.passiveRestMinutes = Math.max(0, passiveRestMinutes);
        }

        public int totalMinutes() {
            return prepMinutes + activeCookMinutes + passiveRestMinutes;
        }
    }

    public static final class DuplicateCandidate {
        public final RecipeEntity existing;
        public final double similarity;

        public DuplicateCandidate(RecipeEntity existing, double similarity) {
            this.existing = existing;
            this.similarity = similarity;
        }
    }

    private RecipeCraftMediaAndDiffUtil() {
    }

    /** Creates an offline high contrast grayscale matrix to sharpen photographed recipe cards. */
    public static ColorMatrix createScanContrastColorMatrix() {
        ColorMatrix grayscale = new ColorMatrix();
        grayscale.setSaturation(0f);
        float contrast = 1.55f;
        float translate = (-0.5f * contrast + 0.5f) * 255f;
        ColorMatrix boost = new ColorMatrix(new float[] {
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
        });
        grayscale.postConcat(boost);
        return grayscale;
    }

    public static String buildVoiceMemoFileName(int recipeId, long nowMillis) {
        return "recipe_" + Math.max(0, recipeId) + "_tip_" + nowMillis + ".m4a";
    }

    public static void addResultPhoto(Context context, int recipeId, ResultPhotoEntry entry) {
        if (context == null || recipeId <= 0 || entry == null || entry.pathOrUri.isEmpty()) return;
        List<ResultPhotoEntry> list = listResultPhotos(context, recipeId);
        list.add(0, entry);
        JSONArray arr = new JSONArray();
        for (ResultPhotoEntry e : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("uri", e.pathOrUri);
                o.put("ts", e.takenAtMillis);
                o.put("cap", e.caption);
                arr.put(o);
            } catch (Exception ex) {
                AppLog.warn(TAG_RESULT_PHOTOS, "Failed encoding photo metadata", ex);
            }
        }
        context.getSharedPreferences(PREFS_RESULTS, Context.MODE_PRIVATE)
                .edit().putString("p_" + recipeId, arr.toString()).apply();
    }

    public static List<ResultPhotoEntry> listResultPhotos(Context context, int recipeId) {
        List<ResultPhotoEntry> out = new ArrayList<>();
        if (context == null || recipeId <= 0) return out;
        String raw = context.getSharedPreferences(PREFS_RESULTS, Context.MODE_PRIVATE)
                .getString("p_" + recipeId, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String uri = o.optString("uri", "");
                if (!uri.isEmpty()) {
                    out.add(new ResultPhotoEntry(uri, o.optLong("ts", 0L), o.optString("cap", "")));
                }
            }
        } catch (Exception ex) {
            AppLog.warn(TAG_RESULT_PHOTOS, "Failed decoding photo metadata", ex);
        }
        return out;
    }

    public static void addVoiceMemo(Context context, int recipeId, VoiceMemoEntry entry) {
        if (context == null || recipeId <= 0 || entry == null || entry.filePath.isEmpty()) return;
        List<VoiceMemoEntry> list = listVoiceMemos(context, recipeId);
        list.add(0, entry);
        JSONArray arr = new JSONArray();
        for (VoiceMemoEntry e : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("path", e.filePath);
                o.put("dur", e.durationMillis);
                o.put("ts", e.recordedAtMillis);
                o.put("lbl", e.label);
                arr.put(o);
            } catch (Exception ex) {
                AppLog.warn(TAG_VOICE_MEMOS, "Failed encoding voice memo metadata", ex);
            }
        }
        context.getSharedPreferences(PREFS_MEMOS, Context.MODE_PRIVATE)
                .edit().putString("m_" + recipeId, arr.toString()).apply();
    }

    public static List<VoiceMemoEntry> listVoiceMemos(Context context, int recipeId) {
        List<VoiceMemoEntry> out = new ArrayList<>();
        if (context == null || recipeId <= 0) return out;
        String raw = context.getSharedPreferences(PREFS_MEMOS, Context.MODE_PRIVATE)
                .getString("m_" + recipeId, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String path = o.optString("path", "");
                if (!path.isEmpty()) {
                    out.add(new VoiceMemoEntry(
                            path, o.optLong("dur", 0L), o.optLong("ts", 0L), o.optString("lbl", "")));
                }
            }
        } catch (Exception ex) {
            AppLog.warn(TAG_VOICE_MEMOS, "Failed decoding voice memo metadata", ex);
        }
        return out;
    }

    /** Finds potential near duplicates using token Jaccard similarity across title and ingredients. */
    public static List<DuplicateCandidate> findNearDuplicates(
            RecipeEntity candidate, List<RecipeEntity> existing, double minThreshold) {
        List<DuplicateCandidate> out = new ArrayList<>();
        if (candidate == null || existing == null || existing.isEmpty()) return out;
        Set<String> targetTokens = tokenize(candidate.getName() + " " + candidate.getIngredients());
        if (targetTokens.isEmpty()) return out;
        for (RecipeEntity r : existing) {
            if (r == null || (candidate.getId() > 0 && r.getId() == candidate.getId())) continue;
            Set<String> tokens = tokenize(r.getName() + " " + r.getIngredients());
            if (tokens.isEmpty()) continue;
            int intersection = 0;
            for (String t : targetTokens) {
                if (tokens.contains(t)) intersection++;
            }
            int union = targetTokens.size() + tokens.size() - intersection;
            double score = union == 0 ? 0.0 : (double) intersection / union;
            if (score >= minThreshold) {
                out.add(new DuplicateCandidate(r, score));
            }
        }
        out.sort((a, b) -> Double.compare(b.similarity, a.similarity));
        return out;
    }

    /** Splits total recipe time into prep, active cooking, and detected passive soak/ferment time. */
    public static TimeBreakdown computeTimeBreakdown(RecipeEntity recipe) {
        if (recipe == null) return new TimeBreakdown(0, 0, 0);
        int soakHours = IndianKitchenCompanionUtil.detectSoakOrFermentHours(
                nonNull(recipe.getName()) + " " + nonNull(recipe.getIngredients())
                        + " " + nonNull(recipe.getInstructions()));
        return new TimeBreakdown(
                recipe.getPrepTimeMinutes(),
                recipe.getCookTimeMinutes(),
                soakHours * 60);
    }

    public static void saveStepNote(Context context, int recipeId, int stepIndex, String note) {
        if (context == null || recipeId <= 0 || stepIndex < 0) return;
        context.getSharedPreferences(PREFS_STEP_NOTES, Context.MODE_PRIVATE)
                .edit()
                .putString("n_" + recipeId + "_" + stepIndex, note == null ? "" : note.trim())
                .apply();
    }

    public static String getStepNote(Context context, int recipeId, int stepIndex) {
        if (context == null || recipeId <= 0 || stepIndex < 0) return "";
        return context.getSharedPreferences(PREFS_STEP_NOTES, Context.MODE_PRIVATE)
                .getString("n_" + recipeId + "_" + stepIndex, "");
    }

    /** Produces a clean line by line visual diff between old and new recipe text. */
    public static List<DiffLine> computeLineDiff(String oldText, String newText) {
        List<String> oldLines = splitNonEmpty(oldText);
        List<String> newLines = splitNonEmpty(newText);
        Set<String> oldSet = new HashSet<>(oldLines);
        Set<String> newSet = new HashSet<>(newLines);
        List<DiffLine> diff = new ArrayList<>();
        for (String line : oldLines) {
            if (!newSet.contains(line)) diff.add(new DiffLine(DiffKind.REMOVED, line));
        }
        for (String line : newLines) {
            if (oldSet.contains(line)) diff.add(new DiffLine(DiffKind.UNCHANGED, line));
            else diff.add(new DiffLine(DiffKind.ADDED, line));
        }
        return diff;
    }

    private static List<String> splitNonEmpty(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        for (String line : raw.split("\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) out.add(trimmed);
        }
        return out;
    }

    private static Set<String> tokenize(String text) {
        Set<String> tokens = new HashSet<>();
        if (text == null) return tokens;
        for (String part : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (part.length() >= 3) tokens.add(part);
        }
        return tokens;
    }

    private static String nonNull(String s) { return s == null ? "" : s; }
}
