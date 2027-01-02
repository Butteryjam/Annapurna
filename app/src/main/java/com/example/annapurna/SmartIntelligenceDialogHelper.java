// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Clean dialog hub wiring Annapurna's 26 offline smart intelligence engines
 * into live Recipe Detail and Grocery List screens without cluttering layouts.
 */
public final class SmartIntelligenceDialogHelper {

    private SmartIntelligenceDialogHelper() {
    }

    public static void showHub(
            @NonNull Activity activity, @NonNull RecipeEntity recipe, int currentStepIndex) {
        CharSequence[] items = new CharSequence[] {
                activity.getString(R.string.smart_opt_cook_tonight),
                activity.getString(R.string.smart_opt_bottlenecks_and_split),
                activity.getString(R.string.smart_opt_speed_and_spice),
                activity.getString(R.string.smart_opt_voice_qa),
                activity.getString(R.string.smart_opt_nl_command),
                activity.getString(R.string.smart_opt_dictation_parse),
                activity.getString(R.string.smart_opt_plan_intelligence),
                activity.getString(R.string.smart_opt_atwater_and_gaps),
                activity.getString(R.string.smart_opt_unit_calibrator),
                activity.getString(R.string.smart_opt_insights_and_families),
                activity.getString(R.string.smart_opt_depletion_check)
        };
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.smart_hub_title)
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            showCookTonightDialog(activity);
                            break;
                        case 1:
                            showBottlenecksAndSplitDialog(activity, recipe, currentStepIndex);
                            break;
                        case 2:
                            showSpeedAndSpiceDialog(activity, recipe);
                            break;
                        case 3:
                            showVoiceQaDialog(activity, recipe, currentStepIndex);
                            break;
                        case 4:
                            showNaturalCommandDialog(activity);
                            break;
                        case 5:
                            showDictationDialog(activity);
                            break;
                        case 6:
                            showPlanIntelligenceDialog(activity);
                            break;
                        case 7:
                            showAtwaterAndGapDialog(activity, recipe);
                            break;
                        case 8:
                            showUnitCalibratorDialog(activity);
                            break;
                        case 9:
                            showInsightsAndFamiliesDialog(activity);
                            break;
                        case 10:
                            showDepletionPreviewDialog(activity, recipe);
                            break;
                        default:
                            break;
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showCookTonightDialog(Activity activity) {
        if (!(activity.getApplication() instanceof AnnapurnaApp)) return;
        ((AnnapurnaApp) activity.getApplication()).getDiskIOExecutor().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(activity.getApplicationContext());
            List<RecipeEntity> vault = db.recipeDao().getAllRecipesList();
            List<PantryItemEntity> pantry = db.pantryDao().getAllPantryItemsList();
            List<SmartPlanningEngineUtil.DinnerPick> picks =
                    SmartPlanningEngineUtil.pickCookTonight(
                            vault, pantry, System.currentTimeMillis(), 3);
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (picks.isEmpty()) {
                    showTextDialog(activity, R.string.smart_opt_cook_tonight,
                            activity.getString(R.string.smart_empty_vault));
                    return;
                }
                CharSequence[] labels = new CharSequence[picks.size()];
                for (int i = 0; i < picks.size(); i++) {
                    SmartPlanningEngineUtil.DinnerPick p = picks.get(i);
                    labels[i] = p.recipe.getName() + "\n" + SmartGeneratedTextLocalizer.localize(activity, p.reason);
                }
                new MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.smart_opt_cook_tonight)
                        .setItems(labels, (d, idx) -> {
                            Intent intent = new Intent(activity, RecipeDetailActivity.class);
                            intent.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, picks.get(idx).recipe.getId());
                            activity.startActivity(intent);
                        })
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            });
        });
    }

    private static void showBottlenecksAndSplitDialog(
            Context context, RecipeEntity recipe, int currentStepIndex) {
        StringBuilder sb = new StringBuilder();
        List<AdaptiveCookingIntelligenceUtil.PrepBottleneck> bottlenecks =
                AdaptiveCookingIntelligenceUtil.detectPrepBottlenecks(recipe);
        sb.append("Prep bottlenecks:\n");
        if (bottlenecks.isEmpty()) {
            sb.append("* None detected. Ready to cook anytime.\n");
        } else {
            for (AdaptiveCookingIntelligenceUtil.PrepBottleneck b : bottlenecks) {
                sb.append("* ").append(b.advice).append("\n");
            }
        }
        String[] steps = recipe.getInstructions() != null
                ? recipe.getInstructions().split("\\r?\\n") : new String[0];
        if (steps.length > 0) {
            int idx = Math.max(0, Math.min(currentStepIndex, steps.length - 1));
            List<String> split = AdaptiveCookingIntelligenceUtil.splitDenseStep(steps[idx]);
            sb.append("\nStep ").append(idx + 1).append(" breakdown:\n");
            for (String s : split) {
                sb.append("* ").append(s).append("\n");
            }
        }
        List<String> ripples = AdaptiveCookingIntelligenceUtil.getSubstitutionRippleHints(
                "curd", recipe.getInstructions());
        if (!ripples.isEmpty()) {
            sb.append("\nCommon swap ripple tip (curd/yogurt):\n* ").append(ripples.get(0));
        }
        showTextDialog(context, R.string.smart_opt_bottlenecks_and_split, sb.toString().trim());
    }

    private static void showSpeedAndSpiceDialog(Context context, RecipeEntity recipe) {
        int listed = recipe.getPrepTimeMinutes() + recipe.getCookTimeMinutes();
        AdaptiveCookingIntelligenceUtil.CalibrationSummary cal =
                AdaptiveCookingIntelligenceUtil.getCalibratedMinutes(context, recipe.getId(), listed);
        double spiceFactor = AdaptiveCookingIntelligenceUtil.getSpiceFactor(context);
        List<String> chiliHints = AdaptiveCookingIntelligenceUtil.suggestChiliAdjustments(
                recipe.getIngredients(), spiceFactor);

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT,
                "Listed time: %d min\nYour calibrated estimate: %d min (%.2fx)\n\n",
                cal.listedMinutes, cal.calibratedMinutes, cal.speedRatio));
        sb.append(String.format(Locale.ROOT, "Household spice factor: %.2fx\n", spiceFactor));
        if (chiliHints.isEmpty()) {
            sb.append("Adjust preference below to auto tune chili lines on future imports.");
        } else {
            for (String h : chiliHints) sb.append("* ").append(h).append("\n");
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.smart_opt_speed_and_spice)
                .setMessage(SmartGeneratedTextLocalizer.localize(context, sb.toString().trim()))
                .setPositiveButton(R.string.smart_spice_milder, (d, w) -> {
                    AdaptiveCookingIntelligenceUtil.recordSpicePreference(context, 0.75);
                    Toast.makeText(context, R.string.smart_saved_toast, Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton(R.string.smart_spice_bolder, (d, w) -> {
                    AdaptiveCookingIntelligenceUtil.recordSpicePreference(context, 1.25);
                    Toast.makeText(context, R.string.smart_saved_toast, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.ok, null)
                .show();
    }

    private static void showVoiceQaDialog(Context context, RecipeEntity recipe, int currentStepIndex) {
        String[] steps = recipe.getInstructions() != null
                ? recipe.getInstructions().split("\\r?\\n") : new String[0];
        final String stepText = steps.length > 0
                ? steps[Math.max(0, Math.min(currentStepIndex, steps.length - 1))] : "";
        EditText input = new EditText(context);
        input.setHint(R.string.smart_voice_qa_hint);
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.smart_opt_voice_qa)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    SmartInputAndVisionUtil.VoiceAnswer ans =
                            SmartInputAndVisionUtil.answerVoiceQuery(
                                    input.getText().toString(), recipe, stepText, 0L);
                    showTextDialog(context, R.string.smart_opt_voice_qa,
                            "[" + ans.action + "] " + ans.spokenText);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public static void showNaturalCommandDialog(@NonNull Context context) {
        EditText input = new EditText(context);
        input.setHint(R.string.smart_nl_command_hint);
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.smart_opt_nl_command)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    List<SmartInputAndVisionUtil.ParsedKitchenCommand> cmds =
                            SmartInputAndVisionUtil.parseNaturalCommand(input.getText().toString());
                    if (cmds.isEmpty()) {
                        showTextDialog(context, R.string.smart_opt_nl_command,
                                context.getString(R.string.smart_no_match));
                        return;
                    }
                    StringBuilder sb = new StringBuilder();
                    for (SmartInputAndVisionUtil.ParsedKitchenCommand c : cmds) {
                        sb.append("* ").append(c.action).append(": ")
                                .append(c.quantityText.isEmpty() ? "" : c.quantityText + " ")
                                .append(c.itemName).append("\n");
                    }
                    showTextDialog(context, R.string.smart_opt_nl_command, sb.toString().trim());
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showDictationDialog(Context context) {
        EditText input = new EditText(context);
        input.setHint(R.string.smart_dictation_hint);
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.smart_opt_dictation_parse)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    SmartInputAndVisionUtil.ParsedDictatedRecipe parsed =
                            SmartInputAndVisionUtil.parseDictatedRecipe(input.getText().toString());
                    String msg = "Title: " + parsed.title
                            + "\nServings: " + parsed.servings
                            + "\nCook min: " + parsed.cookMinutes
                            + "\n\nIngredients:\n" + parsed.ingredients
                            + "\n\nSteps:\n" + parsed.instructions;
                    showTextDialog(context, R.string.smart_opt_dictation_parse, msg);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showPlanIntelligenceDialog(Activity activity) {
        if (!(activity.getApplication() instanceof AnnapurnaApp)) return;
        ((AnnapurnaApp) activity.getApplication()).getDiskIOExecutor().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(activity.getApplicationContext());
            List<MealPlanEntity> plans = db.mealPlanDao().getMealPlansForWeek(MealPlanWeekUtil.getCurrentWeekStartDate());
            List<RecipeEntity> vault = db.recipeDao().getAllRecipesList();
            List<PantryItemEntity> pantry = db.pantryDao().getAllPantryItemsList();
            Map<Integer, RecipeEntity> map = new HashMap<>();
            if (vault != null) {
                for (RecipeEntity r : vault) map.put(r.getId(), r);
            }
            List<SmartPlanningEngineUtil.FatigueWarning> fatigue =
                    SmartPlanningEngineUtil.detectPlanFatigue(plans, map);
            List<SmartPlanningEngineUtil.SharedPrepItem> batch =
                    SmartPlanningEngineUtil.findSharedBatchPrep(plans, map);
            List<SmartPantryAndNutritionBrainUtil.StockoutWarning> stockouts =
                    SmartPantryAndNutritionBrainUtil.predictStockouts(plans, map, pantry);
            List<RecipeEntity> plannedDishes = new ArrayList<>();
            if (plans != null) {
                for (MealPlanEntity p : plans) {
                    RecipeEntity r = map.get(p.getRecipeId());
                    if (r != null) plannedDishes.add(r);
                }
            }
            AdaptiveCookingIntelligenceUtil.KitchenConflictReport conflicts =
                    AdaptiveCookingIntelligenceUtil.resolveKitchenConflicts(plannedDishes, 2);

            StringBuilder sb = new StringBuilder();
            sb.append("Shared batch prep:\n");
            if (batch.isEmpty()) sb.append("* None across current plan.\n");
            for (SmartPlanningEngineUtil.SharedPrepItem item : batch) {
                sb.append("* ").append(item.ingredient).append(" (").append(item.recipeCount).append(" dishes)\n");
            }
            sb.append("\nIngredient fatigue alerts:\n");
            if (fatigue.isEmpty()) sb.append("* Good variety across consecutive days.\n");
            for (SmartPlanningEngineUtil.FatigueWarning w : fatigue) {
                sb.append("* ").append(w.message).append("\n");
            }
            sb.append("\nPredicted missing staples:\n");
            if (stockouts.isEmpty()) sb.append("* Pantry looks covered for planned meals.\n");
            for (int i = 0; i < Math.min(6, stockouts.size()); i++) {
                SmartPantryAndNutritionBrainUtil.StockoutWarning sw = stockouts.get(i);
                sb.append("* ").append(sw.canonicalIngredient)
                        .append(" needed by ").append(sw.firstNeededDay).append("\n");
            }
            if (!conflicts.suggestions.isEmpty()) {
                sb.append("\nEquipment pacing:\n");
                for (String s : conflicts.suggestions) sb.append("* ").append(s).append("\n");
            }
            final String out = sb.toString().trim();
            activity.runOnUiThread(() -> {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    showTextDialog(activity, R.string.smart_opt_plan_intelligence, out);
                }
            });
        });
    }

    private static void showAtwaterAndGapDialog(Context context, RecipeEntity recipe) {
        double cal = parseDoubleSafe(recipe.getCalories());
        double prot = parseDoubleSafe(recipe.getProtein());
        double carbs = parseDoubleSafe(recipe.getCarbs());
        double fat = parseDoubleSafe(recipe.getFats());
        double fiber = parseDoubleSafe(recipe.getFiber());
        SmartPantryAndNutritionBrainUtil.AtwaterAudit audit =
                SmartPantryAndNutritionBrainUtil.auditAtwaterEnergy(cal, prot, carbs, fat);
        List<String> fillers = SmartPantryAndNutritionBrainUtil.findMacroGapFillers(
                (int) Math.round(prot), 60,
                (int) Math.round(fiber), 25,
                (int) Math.round(cal), 1800);
        StringBuilder sb = new StringBuilder();
        sb.append("Atwater check:\n* ").append(audit.issueSummary).append("\n");
        if (!audit.credible) {
            sb.append("* Suggested calories: ").append(audit.suggestedCalories).append(" kcal\n");
        }
        sb.append("\nQuick balance add ons:\n");
        for (String f : fillers) sb.append("* ").append(f).append("\n");
        showTextDialog(context, R.string.smart_opt_atwater_and_gaps, sb.toString().trim());
    }

    private static void showUnitCalibratorDialog(Context context) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * context.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);

        EditText etKatori = new EditText(context);
        etKatori.setInputType(InputType.TYPE_CLASS_NUMBER);
        etKatori.setHint(R.string.smart_unit_katori_hint);
        etKatori.setText(String.format(Locale.ROOT, "%.0f",
                SmartPantryAndNutritionBrainUtil.getHouseholdMeasureMlOrGrams(context, "katori", 150.0)));
        box.addView(etKatori);

        EditText etCup = new EditText(context);
        etCup.setInputType(InputType.TYPE_CLASS_NUMBER);
        etCup.setHint(R.string.smart_unit_cup_hint);
        etCup.setText(String.format(Locale.ROOT, "%.0f",
                SmartPantryAndNutritionBrainUtil.getHouseholdMeasureMlOrGrams(context, "chai_cup", 180.0)));
        box.addView(etCup);

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.smart_opt_unit_calibrator)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    double katori = parseDoubleSafe(etKatori.getText().toString());
                    double cup = parseDoubleSafe(etCup.getText().toString());
                    if (katori > 0) SmartPantryAndNutritionBrainUtil.saveHouseholdMeasure(context, "katori", katori);
                    if (cup > 0) SmartPantryAndNutritionBrainUtil.saveHouseholdMeasure(context, "chai_cup", cup);
                    Toast.makeText(context, R.string.smart_saved_toast, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showInsightsAndFamiliesDialog(Activity activity) {
        if (!(activity.getApplication() instanceof AnnapurnaApp)) return;
        ((AnnapurnaApp) activity.getApplication()).getDiskIOExecutor().execute(() -> {
            List<RecipeEntity> vault = AppDatabase.getInstance(activity.getApplicationContext())
                    .recipeDao().getAllRecipesList();
            SmartPantryAndNutritionBrainUtil.InsightsDigest digest =
                    SmartPantryAndNutritionBrainUtil.buildMonthlyInsightsDigest(
                            vault, System.currentTimeMillis());
            List<SmartPantryAndNutritionBrainUtil.RecipeFamily> families =
                    SmartPantryAndNutritionBrainUtil.clusterRecipeFamilies(vault);
            StringBuilder sb = new StringBuilder();
            sb.append("Fastest weeknight win: ")
                    .append(digest.fastestWeeknightFavorite.isEmpty() ? "Cook more recipes to unlock" : digest.fastestWeeknightFavorite)
                    .append("\nTop category: ").append(digest.topCategory)
                    .append("\nUntouched over 6 months: ").append(digest.untouchedOver6MonthsCount)
                    .append("\nTop repeat ingredients: ");
            for (int i = 0; i < digest.topRepeatedIngredients.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(digest.topRepeatedIngredients.get(i));
            }
            sb.append("\n\nRecipe families:\n");
            if (families.isEmpty()) {
                sb.append("* No close variants found yet.");
            } else {
                for (SmartPantryAndNutritionBrainUtil.RecipeFamily f : families) {
                    sb.append("* ").append(f.familyLabel).append(" (").append(f.members.size()).append(" variants)\n");
                }
            }
            final String text = sb.toString().trim();
            activity.runOnUiThread(() -> {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    showTextDialog(activity, R.string.smart_opt_insights_and_families, text);
                }
            });
        });
    }

    private static void showDepletionPreviewDialog(Context context, RecipeEntity recipe) {
        List<SmartPantryAndNutritionBrainUtil.DepletionSuggestion> items =
                SmartPantryAndNutritionBrainUtil.classifyDepletionItems(recipe.getIngredients());
        StringBuilder countable = new StringBuilder("Track quantity:\n");
        StringBuilder pinches = new StringBuilder("\nLeave stocked (pinch/spice):\n");
        for (SmartPantryAndNutritionBrainUtil.DepletionSuggestion s : items) {
            if (s.likelyCountable) countable.append("* ").append(s.itemName).append("\n");
            else pinches.append("* ").append(s.itemName).append("\n");
        }
        showTextDialog(context, R.string.smart_opt_depletion_check,
                (countable.toString() + pinches.toString()).trim());
    }

    private static void showTextDialog(Context context, int titleRes, String message) {
        new MaterialAlertDialogBuilder(context)
                .setTitle(titleRes)
                .setMessage(SmartGeneratedTextLocalizer.localize(context, message))
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private static double parseDoubleSafe(@Nullable String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0.0;
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }
}
