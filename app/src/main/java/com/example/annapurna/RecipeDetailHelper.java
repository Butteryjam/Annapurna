// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure logic lifted out of RecipeDetailActivity: duplication field copy,
 * share text assembly, meta/nutrition joining, index clamping, and the
 * grocery candidate planning behind "add ingredients to grocery list".
 * No Android types, so every method is unit testable on the JVM.
 */
public final class RecipeDetailHelper {

    /** Canonical (stored) day names, in dialog order. */
    public static final String[] CANONICAL_DAYS = new String[]{
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };

    public static final String DEFAULT_DIFFICULTY = "Easy";
    public static final String META_SEPARATOR = "  \u2022  ";
    public static final String NUTRITION_SEPARATOR = "   ";
    /** Shown as the total time when a recipe stores no prep/cook time. */
    public static final int FALLBACK_TOTAL_MINUTES = 15;
    public static final int MIN_SERVINGS = 1;
    public static final int MAX_SERVINGS = 50;
    /** Quick portion sizes, in the order their chips are shown. */
    public static final double[] PORTION_MULTIPLIERS = {0.5, 1, 2, 3};

    private RecipeDetailHelper() {
    }

    public static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    /** Keep display order and omit private notes, tips and local media paths. */
    public static String buildBulkMarkdown(List<RecipeEntity> recipes, String ingredientsTitle,
                                           String instructionsTitle) {
        StringBuilder document = new StringBuilder();
        for (RecipeEntity recipe : recipes) {
            if (document.length() > 0) {
                document.append("\n---\n\n");
            }
            document.append("# ").append(recipe.getName()).append("\n");
            List<String> ingredients = RecipeScalerUtil.parseIngredientLines(recipe.getIngredients());
            if (!ingredients.isEmpty()) {
                document.append("\n## ").append(ingredientsTitle).append("\n\n");
                for (String ingredient : ingredients) {
                    document.append("- ").append(ingredient).append("\n");
                }
            }
            List<String> steps = RecipeScalerUtil.parseInstructionSteps(recipe.getInstructions(), null);
            if (!steps.isEmpty()) {
                document.append("\n## ").append(instructionsTitle).append("\n\n");
                document.append(String.join("\n\n", steps)).append("\n");
            }
        }
        return document.toString();
    }

    /** Returns a shareable external HTTP(S) URL, never a local media URI or path. */
    private static String getShareableSourceUrl(String rawUrl) {
        if (!hasText(rawUrl)) {
            return null;
        }

        String candidate = rawUrl.trim();
        try {
            URI uri = new URI(candidate);
            String scheme = uri.getScheme();
            if (uri.getHost() == null || uri.getHost().trim().isEmpty()
                    || (!"http".equalsIgnoreCase(scheme)
                    && !"https".equalsIgnoreCase(scheme))) {
                return null;
            }
            return candidate;
        } catch (URISyntaxException e) {
            return null;
        }
    }

    public static int clampServingCount(int servingCount) {
        return Math.max(MIN_SERVINGS, Math.min(MAX_SERVINGS, servingCount));
    }

    /**
     * Servings for a portion chip. Rounds up so that nobody gets less food, and
     * stops at {@link #MAX_SERVINGS}, or at the recipe's own size if that is larger.
     */
    public static int servingsForMultiplier(int baseServings, double multiplier) {
        int limit = Math.max(baseServings, MAX_SERVINGS);
        int servings = (int) Math.ceil(baseServings * multiplier);
        return Math.max(MIN_SERVINGS, Math.min(limit, servings));
    }

    /** Index in {@link #PORTION_MULTIPLIERS} that matches the servings shown, or -1 if none does. */
    public static int selectedPortionIndex(int baseServings, int servingCount) {
        int match = -1;
        for (int i = 0; i < PORTION_MULTIPLIERS.length; i++) {
            // Rounding and the limit can give two chips the same servings; the original size wins.
            if (PORTION_MULTIPLIERS[i] == 1 && servingCount == baseServings) return i;
            if (match < 0 && servingsForMultiplier(baseServings, PORTION_MULTIPLIERS[i]) == servingCount) {
                match = i;
            }
        }
        return match;
    }

    /** Clamps a step index into range; an empty step list clamps to 0. */
    public static int clampStepIndex(int index, int stepCount) {
        if (stepCount <= 0) {
            return 0;
        }
        return Math.max(0, Math.min(index, stepCount - 1));
    }

    private static final java.util.regex.Pattern DURATION_PATTERN =
            java.util.regex.Pattern.compile("(?i)\\b(\\d{1,3})\\s*(?:min|mins|minute|minutes|hr|hrs|hour|hours)\\b");

    /**
     * Extracts timer duration in minutes from step instruction text (e.g. "Simmer for 15 minutes").
     * Returns 0 if no duration pattern is detected.
     */
    public static int extractStepTimerMinutes(String stepText) {
        if (stepText == null || stepText.trim().isEmpty()) {
            return 0;
        }
        java.util.regex.Matcher matcher = DURATION_PATTERN.matcher(stepText);
        if (matcher.find()) {
            try {
                String numStr = matcher.group(1);
                String fullMatch = matcher.group(0);
                if (numStr != null && fullMatch != null) {
                    int val = Integer.parseInt(numStr);
                    if (fullMatch.toLowerCase(Locale.US).contains("hr") || fullMatch.toLowerCase(Locale.US).contains("hour")) {
                        return (int) Math.min(Integer.MAX_VALUE, (long) val * 60);
                    }
                    return val;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return 0;
    }

    public static int totalTimeMinutes(RecipeEntity recipe) {
        long total = (long) Math.max(0, recipe.getPrepTimeMinutes())
                + Math.max(0, recipe.getCookTimeMinutes());
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    /**
     * Formats prep + cook time for display, e.g. "45 mins" or "1 hr 15 mins".
     * Negative values are treated as zero; a zero total formats as "0 mins".
     */
    public static String calculateTotalTimeMinutes(int prepMinutes, int cookMinutes) {
        long totalLong = (long) Math.max(0, prepMinutes) + Math.max(0, cookMinutes);
        int total = (int) Math.min(Integer.MAX_VALUE, totalLong);
        int hours = total / 60;
        int minutes = total % 60;
        if (hours == 0) {
            return minutes + " mins";
        }
        if (minutes == 0) {
            return hours + " hr";
        }
        return hours + " hr " + minutes + " mins";
    }

    public static int displayTotalMinutes(RecipeEntity recipe) {
        int total = totalTimeMinutes(recipe);
        return total > 0 ? total : FALLBACK_TOTAL_MINUTES;
    }

    /** Stored difficulty as-is, or the default when blank. */
    public static String difficultyOrDefault(RecipeEntity recipe) {
        return hasText(recipe.getDifficulty()) ? recipe.getDifficulty() : DEFAULT_DIFFICULTY;
    }

    public static String joinMetaParts(List<String> parts) {
        return String.join(META_SEPARATOR, parts);
    }

    public static String joinNutritionParts(List<String> parts) {
        return String.join(NUTRITION_SEPARATOR, parts).trim();
    }

    /**
     * Calculates proportional calorie percentage distribution for Protein (4 kcal/g),
     * Carbs (4 kcal/g), and Fats (9 kcal/g). Returns int array [proteinPct, carbsPct, fatsPct].
     */
    public static int[] calculateMacroPercentages(float proteinGrams, float carbsGrams, float fatsGrams) {
        float pCal = Math.max(0, proteinGrams) * 4.0f;
        float cCal = Math.max(0, carbsGrams) * 4.0f;
        float fCal = Math.max(0, fatsGrams) * 9.0f;
        float totalCal = pCal + cCal + fCal;
        if (totalCal <= 0) {
            return new int[]{0, 0, 0};
        }
        int pPct = Math.round((pCal / totalCal) * 100.0f);
        int cPct = Math.round((cCal / totalCal) * 100.0f);
        int fPct = Math.max(0, 100 - (pPct + cPct));
        return new int[]{pPct, cPct, fPct};
    }

    /**
     * Field-by-field copy for the duplicate action. The copy is a new row:
     * no id, not a favourite, playback position reset. Label assignments live
     * in another table; {@link RecipeRepository#insertDuplicate} copies them.
     */
    public static RecipeEntity duplicateOf(RecipeEntity source, String copyName) {
        if (source == null) {
            return null;
        }
        RecipeEntity copy = new RecipeEntity(
                copyName, source.getChef(), source.getCategory(), source.getVideoPath());
        copy.setSecretTip(source.getSecretTip());
        copy.setOccasion(source.getOccasion());
        copy.setCookingNotes(source.getCookingNotes());
        copy.setIngredients(source.getIngredients());
        copy.setInstructions(source.getInstructions());
        copy.setCalories(source.getCalories());
        copy.setProtein(source.getProtein());
        copy.setCarbs(source.getCarbs());
        copy.setFats(source.getFats());
        copy.setFiber(source.getFiber());
        copy.setSugar(source.getSugar());
        copy.setSodium(source.getSodium());
        copy.setSaturatedFat(source.getSaturatedFat());
        copy.setServingWeightGrams(source.getServingWeightGrams());
        copy.setNutritionSource(source.getNutritionSource());
        copy.setSourceLanguage(source.getSourceLanguage());
        copy.setOriginalName(source.getOriginalName());
        copy.setOriginalIngredients(source.getOriginalIngredients());
        copy.setOriginalInstructions(source.getOriginalInstructions());
        copy.setCookware(source.getCookware());
        copy.setDietaryTags(source.getDietaryTags());
        copy.setYieldText(source.getYieldText());
        copy.setIntroSkipSeconds(source.getIntroSkipSeconds());
        copy.setPrepTimeMinutes(source.getPrepTimeMinutes());
        copy.setCookTimeMinutes(source.getCookTimeMinutes());
        copy.setDifficulty(source.getDifficulty());
        copy.setServings(source.getServings());
        copy.setFavorite(false);
        copy.setVideoSource(source.getVideoSource());
        copy.setThumbnailUrl(source.getThumbnailUrl());
        copy.setVideoPlaybackPosition(0L);
        copy.setUpdatedAtMillis(System.currentTimeMillis());
        return copy;
    }

    /** Ingredient lines parsed, scaled to the serving count, and converted. */
    public static List<String> scaledIngredientLines(
            String rawIngredients, int baseServings, int servingCount, boolean useMetricUnits) {
        List<String> scaled = new ArrayList<>();
        for (String line : RecipeScalerUtil.parseIngredientLines(rawIngredients)) {
            scaled.add(RecipeScalerUtil.scaleAndConvertIngredientLine(
                    line, baseServings, servingCount, useMetricUnits));
        }
        return scaled;
    }

    /** Already-localised labels for {@link #buildPlainTextShare}. */
    public static final class ShareLabels {
        public final String chefLabel;
        public final String videoLinkLabel;
        public final String ingredientsHeader;
        public final String instructionsLabel;
        /** Formatted occasion line, or null when the recipe has no occasion. */
        public final String occasionLabel;
        public final String secretTipLabel;
        public final String notesLabel;
        public final String footer;

        public ShareLabels(String chefLabel, String videoLinkLabel, String ingredientsHeader,
                           String instructionsLabel, String occasionLabel, String secretTipLabel,
                           String notesLabel, String footer) {
            this.chefLabel = chefLabel;
            this.videoLinkLabel = videoLinkLabel;
            this.ingredientsHeader = ingredientsHeader;
            this.instructionsLabel = instructionsLabel;
            this.occasionLabel = occasionLabel;
            this.secretTipLabel = secretTipLabel;
            this.notesLabel = notesLabel;
            this.footer = footer;
        }
    }

    /** Plain-text share body; scaled ingredient lines are supplied by the caller. */
    public static String buildPlainTextShare(
            RecipeEntity recipe, ShareLabels labels, List<String> scaledIngredients,
            boolean includeSourceLink) {
        StringBuilder shareText = new StringBuilder();
        shareText.append("*").append(recipe.getName()).append("*\n");
        shareText.append(labels.chefLabel).append("\n\n");

        String sourceUrl = includeSourceLink
                ? getShareableSourceUrl(recipe.getVideoPath()) : null;
        if (sourceUrl != null) {
            shareText.append(labels.videoLinkLabel).append(": ").append(sourceUrl).append("\n\n");
        }
        if (scaledIngredients != null && !scaledIngredients.isEmpty()) {
            shareText.append("*").append(labels.ingredientsHeader).append(":*\n");
            for (String item : scaledIngredients) {
                shareText.append("- ").append(item).append("\n");
            }
            shareText.append("\n");
        }
        if (hasText(recipe.getInstructions())) {
            shareText.append("*").append(labels.instructionsLabel).append(":*\n")
                    .append(recipe.getInstructions()).append("\n\n");
        }
        if (labels.occasionLabel != null) {
            shareText.append(labels.occasionLabel).append("\n\n");
        }
        if (hasText(recipe.getSecretTip())) {
            shareText.append(labels.secretTipLabel).append(": ")
                    .append(recipe.getSecretTip()).append("\n\n");
        }
        if (hasText(recipe.getCookingNotes())) {
            shareText.append(labels.notesLabel).append(": ")
                    .append(recipe.getCookingNotes()).append("\n\n");
        }

        shareText.append(labels.footer);
        return shareText.toString();
    }

    /** Lower-cased trimmed names of unpurchased grocery items, for de-duplication. */
    public static Set<String> unpurchasedGroceryKeys(List<GroceryItemEntity> items) {
        Set<String> keys = new HashSet<>();
        if (items != null) {
            for (GroceryItemEntity item : items) {
                if (item != null && !item.isPurchased() && item.getName() != null) {
                    keys.add(item.getName().trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        return keys;
    }

    static Set<String> groceryNameKeys(List<String> names) {
        Set<String> keys = new HashSet<>();
        for (String name : names) {
            if (name != null) keys.add(name.trim().toLowerCase(Locale.ROOT));
        }
        return keys;
    }

    public enum GroceryCandidateState {
        NEW, ON_LIST, IN_PANTRY
    }

    /**
     * Classifies each candidate ingredient against the current grocery list
     * and pantry, in candidate order. On-list wins over in-pantry.
     */
    public static List<GroceryCandidateState> classifyGroceryCandidates(
            List<String> candidateNames, Set<String> existingKeys,
            List<PantryItemEntity> pantryItems) {
        List<String> pantryNames = new ArrayList<>();
        if (pantryItems != null) {
            for (PantryItemEntity item : pantryItems) {
                if (item != null) pantryNames.add(item.getName());
            }
        }
        return classifyGroceryCandidatesByPantryNames(candidateNames, existingKeys, pantryNames);
    }

    static List<GroceryCandidateState> classifyGroceryCandidatesByPantryNames(
            List<String> candidateNames, Set<String> existingKeys, List<String> pantryNames) {
        List<GroceryCandidateState> states = new ArrayList<>();
        if (candidateNames == null) {
            return states;
        }
        for (String candidate : candidateNames) {
            boolean onList = existingKeys != null
                    && existingKeys.contains(candidate.trim().toLowerCase(Locale.ROOT));
            boolean inPantry = false;
            if (pantryNames != null) {
                for (String pantryName : pantryNames) {
                    if (RecipeScalerUtil.matchesPantryItem(candidate, pantryName)) {
                        inPantry = true;
                        break;
                    }
                }
            }
            states.add(onList ? GroceryCandidateState.ON_LIST
                    : inPantry ? GroceryCandidateState.IN_PANTRY
                    : GroceryCandidateState.NEW);
        }
        return states;
    }

    /** Outcome of planning a grocery insert: rows to add plus duplicates skipped. */
    public static final class GroceryInsertPlan {
        public final List<GroceryItemEntity> itemsToAdd;
        public final int skippedDuplicates;

        GroceryInsertPlan(List<GroceryItemEntity> itemsToAdd, int skippedDuplicates) {
            this.itemsToAdd = itemsToAdd;
            this.skippedDuplicates = skippedDuplicates;
        }
    }

    /**
     * Picks which selected names still need inserting. {@code existingKeys}
     * is updated as names are accepted, so duplicates inside the selection
     * itself are skipped too.
     */
    public static GroceryInsertPlan planGroceryInsert(
            List<String> selectedNames, Set<String> existingKeys, String recipeName) {
        List<GroceryItemEntity> itemsToAdd = new ArrayList<>();
        int skipped = 0;
        if (selectedNames != null) {
            for (String candidate : selectedNames) {
                if (existingKeys.add(candidate.trim().toLowerCase(Locale.ROOT))) {
                    itemsToAdd.add(new GroceryItemEntity(candidate, recipeName));
                } else {
                    skipped++;
                }
            }
        }
        return new GroceryInsertPlan(itemsToAdd, skipped);
    }

    /**
     * Scans recipe ingredients for common allergen keywords.
     */
    public static List<String> detectAllergens(String ingredients) {
        List<String> allergens = new ArrayList<>();
        if (ingredients == null || ingredients.trim().isEmpty()) return allergens;
        String lower = ingredients.toLowerCase(Locale.ROOT);

        if (java.util.regex.Pattern.compile("\\b(?:milk|paneer|curd|ghee|cheese|butter|cream|dahi|yogurt|whey|malai|khoya)s?\\b").matcher(lower).find()) {
            allergens.add("Dairy");
        }
        if (java.util.regex.Pattern.compile("(?<!coco|butter|chest|donut|minute|nutmeg)\\b(?:peanuts?|groundnuts?|almonds?|badam|cashews?|kaju|walnuts?|pistachios?|pista|hazelnuts?|pecans?|macadamia|nuts?)\\b").matcher(lower).find()) {
            allergens.add("Nuts");
        }
        if (java.util.regex.Pattern.compile("\\b(?:wheat|maida|atta|barley|flour|semolina|sooji|rava|bread|pasta|roti|rye)s?\\b").matcher(lower).find()) {
            allergens.add("Gluten");
        }
        if (java.util.regex.Pattern.compile("\\b(?:soy|tofu|soya|edamame|miso)s?\\b").matcher(lower).find()) {
            allergens.add("Soy");
        }
        return allergens;
    }

    /**
     * Estimates Glycemic Index category from ingredient profile.
     */
    public static String estimateGlycemicIndex(String ingredients) {
        if (ingredients == null || ingredients.trim().isEmpty()) return "Low GI";
        String lower = ingredients.toLowerCase(Locale.ROOT);
        if (lower.contains("sugar") || lower.contains("jaggery") || lower.contains("maida") || lower.contains("potato") || lower.contains("white rice")) {
            return "High GI";
        }
        if (lower.contains("poha") || lower.contains("sooji") || lower.contains("wheat") || lower.contains("honey")) {
            return "Medium GI";
        }
        return "Low GI";
    }

    /**
     * Predicts adjusted cooking duration in minutes when scaling recipe servings.
     */
    public static int predictAdjustedCookTime(RecipeEntity recipe, int scaledServings) {
        if (recipe == null) return 15;
        int baseTotal = displayTotalMinutes(recipe);
        int baseServings = Math.max(1, recipe.getServings());
        if (scaledServings <= 0 || scaledServings == baseServings) {
            return baseTotal;
        }
        float ratio = scaledServings / (float) baseServings;
        int adjusted = Math.round(baseTotal * (float) Math.sqrt(ratio));
        return Math.max(5, adjusted);
    }

    /** Average adult reading speed assumed for recipe instructions. */
    private static final int WORDS_PER_MINUTE = 200;

    /**
     * Estimates how long the instructions take to read, in seconds,
     * rounded up. Returns 0 for null or blank text.
     */
    public static int calculateEstimatedReadingTimeSeconds(String instructions) {
        if (!hasText(instructions)) {
            return 0;
        }
        int wordCount = instructions.trim().split("\\s+").length;
        return (int) Math.ceil(wordCount * 60.0 / WORDS_PER_MINUTE);
    }

}
