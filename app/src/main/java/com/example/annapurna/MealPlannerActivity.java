// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.OneShotPreDrawListener;

import com.example.annapurna.databinding.ActivityMealPlannerBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;

public class MealPlannerActivity extends BaseActivity {

    private static final String[] CANONICAL_DAYS = new String[]{
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };

    static final String EXTRA_WIDGET_SLOT = "widget_meal_slot";
    private static final String[] WIDGET_MEAL_TYPES = {"Breakfast", "Lunch", "Snacks", "Dinner"};

    private static final String STATE_CURRENT_DAY = "current_day";
    private static final String STATE_SCROLL_POSITIONS = "meal_planner_scroll_positions";

    private ActivityMealPlannerBinding binding;
    private String currentDay = "Monday";
    private volatile String loadedDay;
    private volatile String loadedWeek;
    private final java.util.concurrent.atomic.AtomicBoolean groceryGenerateInFlight =
            new java.util.concurrent.atomic.AtomicBoolean();
    private String weekStartDate;
    private AppDatabase db;
    private ExecutorService diskExecutor;
    private final Map<String, MealPlanEntity> currentDayPlans = new HashMap<>();
    private final MealPlannerScrollState scrollState = new MealPlannerScrollState(CANONICAL_DAYS);
    private final java.util.concurrent.atomic.AtomicInteger dayLoadGeneration =
            new java.util.concurrent.atomic.AtomicInteger();
    private MealPlannerNutritionHelper.NutritionTotals lastDailyTotals =
            new MealPlannerNutritionHelper.NutritionTotals(0, 0, 0, 0, 0);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMealPlannerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        db = AppDatabase.getInstance(getApplicationContext());
        diskExecutor = ((AnnapurnaApp) getApplication()).getDiskIOExecutor();
        weekStartDate = MealPlanWeekUtil.getCurrentWeekStartDate();

        binding.btnMealPlannerBack.setOnClickListener(v -> finish());
        AccessibilityUtils.setHeading(binding.tvSelectedDayHeader);

        // Keep the selected day across a fold/unfold or rotation resize.
        String savedDay = savedInstanceState != null
                ? savedInstanceState.getString(STATE_CURRENT_DAY) : null;
        currentDay = isCanonicalDay(savedDay) ? savedDay : getTodayCanonicalDay();
        if (savedInstanceState != null) {
            scrollState.restorePositions(savedInstanceState.getIntArray(STATE_SCROLL_POSITIONS));
        }
        applyAdaptivePlannerLayout();
        binding.tvSelectedDayHeader.setText(getString(R.string.day_meal_schedule, localizeDay(currentDay)));
        selectChipForDay(binding.cgDaysOfWeek, currentDay);
        setupDaySelector(binding.cgDaysOfWeek);
        setupSlotListeners();
        updateSlotUI("Breakfast", binding.cardBreakfast,
                binding.tvBreakfastRecipeName, binding.btnPlanBreakfast);
        updateSlotUI("Lunch", binding.cardLunch,
                binding.tvLunchRecipeName, binding.btnPlanLunch);
        updateSlotUI("Snacks", binding.cardSnacks,
                binding.tvSnacksRecipeName, binding.btnPlanSnacks);
        updateSlotUI("Dinner", binding.cardDinner,
                binding.tvDinnerRecipeName, binding.btnPlanDinner);

        setupDailyTargetsCard();
        binding.btnGenerateGroceryList.setOnClickListener(v -> generateGroceryListFromWeekPlan());
        binding.btnShareMealPlan.setOnClickListener(v -> showShareMealPlanDialog());
        binding.btnShareMealPlan.setOnLongClickListener(v -> {
            final String targetWeek = weekStartDate;
            diskExecutor.execute(() -> {
                List<MealPlanEntity> plans = db.mealPlanDao().getMealPlansForWeek(targetWeek);
                List<RecipeEntity> recipes = db.recipeDao().getAllRecipesList();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    MealPlannerToolsDialogHelper.showMenu(this, plans, recipes, shifted ->
                            diskExecutor.execute(() -> {
                                db.mealPlanDao().replaceWeekWithExistingPlans(targetWeek, shifted);
                                TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
                                runOnUiThread(() -> {
                                    if (!isFinishing() && !isDestroyed()) {
                                        Toast.makeText(this, R.string.planner_tools_shifted_toast, Toast.LENGTH_SHORT).show();
                                        loadMealPlansForDay(currentDay);
                                    }
                                });
                            }));
                });
            });
            return true;
        });
        binding.btnCopyDay.setOnClickListener(v -> openCopyDayDialog());
        binding.btnCopyPreviousWeek.setOnClickListener(v -> openCopyPreviousWeekDialog());
        binding.btnWeeklyTemplates.setOnClickListener(v -> openWeeklyTemplatesDialog());
        binding.btnClearWeek.setOnClickListener(v -> confirmClearWeek());
        binding.btnDayOverflow.setOnClickListener(this::showDayOverflowMenu);
        int widgetSlot = getIntent().getIntExtra(EXTRA_WIDGET_SLOT, 0);
        if (widgetSlot >= 1 && widgetSlot <= WIDGET_MEAL_TYPES.length) {
            showWidgetSlotRecipes(widgetSlot - 1);
        }
    }

    static List<RecipeEntity> widgetSlotChoices(AppDatabase db, String week, String day, int slot) {
        List<MealPlanEntity> meals = TodayMealWidgetProvider.groupMeals(
                db.mealPlanDao().getMealPlansForDay(week, day)).get(slot);
        List<RecipeEntity> choices = new ArrayList<>();
        for (MealPlanEntity meal : meals) {
            if (meal.getRecipeId() <= 0) continue;
            RecipeEntity recipe = db.recipeDao().getRecipeByIdDirect(meal.getRecipeId());
            if (recipe != null) choices.add(recipe);
        }
        return choices;
    }

    // Resolve the tapped widget row from Room at launch, not from the
    // planner's single-entry map (which loses differently cased meal types).
    private void showWidgetSlotRecipes(int slot) {
        final String day = getTodayCanonicalDay();
        final String week = MealPlanWeekUtil.getCurrentWeekStartDate();
        diskExecutor.execute(() -> {
            List<RecipeEntity> choices = widgetSlotChoices(db, week, day, slot);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                getIntent().removeExtra(EXTRA_WIDGET_SLOT);
                if (choices.isEmpty()) return;
                CharSequence[] names = new CharSequence[choices.size()];
                for (int i = 0; i < choices.size(); i++) names[i] = choices.get(i).getName();
                new MaterialAlertDialogBuilder(this)
                        .setTitle(getString(R.string.dialog_select_recipe_slot,
                                localizeDay(day), localizeMealType(WIDGET_MEAL_TYPES[slot])))
                        .setItems(names, (dialog, position) -> {
                            Intent detail = new Intent(this, RecipeDetailActivity.class);
                            detail.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID,
                                    choices.get(position).getId());
                            startActivity(detail);
                        })
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            });
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_CURRENT_DAY, currentDay);
        scrollState.remember(currentDay, binding.mealPlannerScroll.getScrollY());
        outState.putIntArray(STATE_SCROLL_POSITIONS, scrollState.snapshot());
    }

    private static boolean isCanonicalDay(String day) {
        if (day == null) {
            return false;
        }
        for (String canonical : CANONICAL_DAYS) {
            if (canonical.equals(day)) {
                return true;
            }
        }
        return false;
    }

    /**
     * On medium/expanded windows, arrange the four meal slots as a 2x2 grid
     * so the extra width is used while each slot stays readable. Compact
     * windows keep the stacked single column from the layout file. The cards
     * themselves (and their listeners) are moved, not recreated.
     */
    private void applyAdaptivePlannerLayout() {
        int windowWidthDp = getResources().getConfiguration().screenWidthDp;
        if (AdaptiveLayout.mealPlannerColumns(windowWidthDp) < 2) {
            return;
        }
        LinearLayout container = binding.layoutPlannerSlots;
        View[] cards = {binding.cardBreakfast, binding.cardLunch,
                binding.cardSnacks, binding.cardDinner};
        for (View card : cards) {
            container.removeView(card);
        }
        int gapPx = Math.round(6 * getResources().getDisplayMetrics().density);
        int rowBottomPx = Math.round(12 * getResources().getDisplayMetrics().density);
        // Insert the rows after the daily nutrition card (index 0).
        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 2; col++) {
                LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (col == 0) {
                    cardParams.setMarginEnd(gapPx);
                } else {
                    cardParams.setMarginStart(gapPx);
                }
                row.addView(cards[rowIndex * 2 + col], cardParams);
            }
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = rowBottomPx;
            container.addView(row, 1 + rowIndex, rowParams);
        }
    }

    private String getTodayCanonicalDay() {
        switch (Calendar.getInstance(Locale.US).get(Calendar.DAY_OF_WEEK)) {
            case Calendar.TUESDAY:
                return "Tuesday";
            case Calendar.WEDNESDAY:
                return "Wednesday";
            case Calendar.THURSDAY:
                return "Thursday";
            case Calendar.FRIDAY:
                return "Friday";
            case Calendar.SATURDAY:
                return "Saturday";
            case Calendar.SUNDAY:
                return "Sunday";
            case Calendar.MONDAY:
            default:
                return "Monday";
        }
    }

    private void selectChipForDay(ChipGroup cgDaysOfWeek, String day) {
        if (cgDaysOfWeek == null) return;
        if ("Tuesday".equals(day)) cgDaysOfWeek.check(R.id.chipTuesday);
        else if ("Wednesday".equals(day)) cgDaysOfWeek.check(R.id.chipWednesday);
        else if ("Thursday".equals(day)) cgDaysOfWeek.check(R.id.chipThursday);
        else if ("Friday".equals(day)) cgDaysOfWeek.check(R.id.chipFriday);
        else if ("Saturday".equals(day)) cgDaysOfWeek.check(R.id.chipSaturday);
        else if ("Sunday".equals(day)) cgDaysOfWeek.check(R.id.chipSunday);
        else cgDaysOfWeek.check(R.id.chipMonday);
    }

    @Override
    protected void onResume() {
        super.onResume();
        weekStartDate = MealPlanWeekUtil.getCurrentWeekStartDate();
        loadMealPlansForDay(currentDay);
    }

    private void setupDaySelector(ChipGroup cgDaysOfWeek) {
        if (cgDaysOfWeek == null) return;

        cgDaysOfWeek.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int checkedId = checkedIds.isEmpty() ? View.NO_ID : checkedIds.get(0);
            final String selectedDay;
            if (checkedId == R.id.chipMonday) selectedDay = "Monday";
            else if (checkedId == R.id.chipTuesday) selectedDay = "Tuesday";
            else if (checkedId == R.id.chipWednesday) selectedDay = "Wednesday";
            else if (checkedId == R.id.chipThursday) selectedDay = "Thursday";
            else if (checkedId == R.id.chipFriday) selectedDay = "Friday";
            else if (checkedId == R.id.chipSaturday) selectedDay = "Saturday";
            else if (checkedId == R.id.chipSunday) selectedDay = "Sunday";
            else return;

            if (selectedDay.equals(currentDay)) return;
            scrollState.remember(currentDay, binding.mealPlannerScroll.getScrollY());
            scrollState.beginRestore();
            currentDay = selectedDay;

            binding.tvSelectedDayHeader.setText(getString(R.string.day_meal_schedule, localizeDay(currentDay)));
            AccessibilityUtils.announce(binding.getRoot(), getString(
                    R.string.announce_day_selected, localizeDay(currentDay)));
            loadMealPlansForDay(currentDay);
        });
    }

    private void setupSlotListeners() {
        binding.btnPlanBreakfast.setOnClickListener(v -> openRecipePickerDialog("Breakfast"));
        binding.btnPlanLunch.setOnClickListener(v -> openRecipePickerDialog("Lunch"));
        binding.btnPlanSnacks.setOnClickListener(v -> openRecipePickerDialog("Snacks"));
        binding.btnPlanDinner.setOnClickListener(v -> openRecipePickerDialog("Dinner"));

        binding.cardBreakfast.setOnClickListener(v -> openPlannedRecipe("Breakfast"));
        binding.cardBreakfast.setOnLongClickListener(v -> confirmClearSingleSlot("Breakfast"));

        binding.cardLunch.setOnClickListener(v -> openPlannedRecipe("Lunch"));
        binding.cardLunch.setOnLongClickListener(v -> confirmClearSingleSlot("Lunch"));

        binding.cardSnacks.setOnClickListener(v -> openPlannedRecipe("Snacks"));
        binding.cardSnacks.setOnLongClickListener(v -> confirmClearSingleSlot("Snacks"));

        binding.cardDinner.setOnClickListener(v -> openPlannedRecipe("Dinner"));
        binding.cardDinner.setOnLongClickListener(v -> confirmClearSingleSlot("Dinner"));
    }

    private boolean isLoadedCurrentDay() {
        return currentDay.equals(loadedDay) && weekStartDate != null
                && weekStartDate.equals(loadedWeek);
    }

    private boolean confirmClearSingleSlot(String mealType) {
        if (!isLoadedCurrentDay()) return false;
        final String targetDay = currentDay;
        MealPlanEntity plan = currentDayPlans.get(mealType);
        if (plan == null || plan.getRecipeId() <= 0) {
            return false;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_clear_meal_plan)
                .setMessage(getString(R.string.dialog_clear_slot_message, localizeDay(targetDay), localizeMealType(mealType)))
                .setPositiveButton(R.string.action_remove, (d, w) -> clearMealSlot(targetDay, mealType))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
        return true;
    }

    private void confirmClearWeek() {
        final String targetWeek = weekStartDate;
        diskExecutor.execute(() -> {
            List<MealPlanEntity> all = db.mealPlanDao().getMealPlansForWeek(targetWeek);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (all.isEmpty()) {
                    Toast.makeText(this, R.string.toast_no_meals_planned_week, Toast.LENGTH_SHORT).show();
                    return;
                }
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.dialog_clear_week_title)
                        .setMessage(R.string.dialog_clear_week_message)
                        .setPositiveButton(R.string.action_clear_week, (d, w) -> {
                            final List<MealPlanEntity> backup = new ArrayList<>(all);
                            diskExecutor.execute(() -> {
                                db.mealPlanDao().deleteMealPlansForWeek(targetWeek);
                                TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
                                runOnUiThread(() -> {
                                    if (!isFinishing() && !isDestroyed()) {
                                        loadMealPlansForDay(currentDay);
                                        com.google.android.material.snackbar.Snackbar.make(
                                                binding.getRoot(),
                                                R.string.toast_week_cleared,
                                                com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
                                                .setAction(R.string.action_undo, v -> diskExecutor.execute(() -> {
                                                    db.mealPlanDao().restoreExistingMealPlans(backup);
                                                    TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
                                                    runOnUiThread(() -> {
                                                        if (!isFinishing() && !isDestroyed()) {
                                                            loadMealPlansForDay(currentDay);
                                                        }
                                                    });
                                                }))
                                                .show();
                                    }
                                });
                            });
                        })
                        .setNegativeButton(R.string.action_cancel, null)
                        .show();
            });
        });
    }

    private void showDayOverflowMenu(View anchor) {
        PopupMenu menu = DialogUi.popupMenu(this, anchor);
        menu.getMenu().add(R.string.action_clear_day);
        menu.setOnMenuItemClickListener(item -> {
            confirmClearDay(currentDay);
            return true;
        });
        menu.show();
    }

    private void confirmClearDay(String day) {
        diskExecutor.execute(() -> {
            List<MealPlanEntity> toClear = MealPlanFormatterUtil.getPlansToClear(
                    db.mealPlanDao().getMealPlansForWeek(weekStartDate), day);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (toClear.isEmpty()) {
                    Toast.makeText(this, getString(R.string.toast_no_meals_planned_day, localizeDay(day)),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.action_clear_day)
                        .setMessage(getString(R.string.dialog_clear_day_message, localizeDay(day)))
                        .setPositiveButton(R.string.action_clear_day, (d, w) -> clearDay(day, toClear))
                        .setNegativeButton(R.string.action_cancel, null)
                        .show();
            });
        });
    }

    private void clearDay(String day, List<MealPlanEntity> removedPlans) {
        diskExecutor.execute(() -> {
            db.runInTransaction(() -> {
                for (MealPlanEntity plan : removedPlans) {
                    db.mealPlanDao().deleteMealPlan(plan.getWeekStartDate(), plan.getDayOfWeek(), plan.getMealType());
                }
            });
            TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                loadMealPlansForDay(currentDay);
                Snackbar.make(binding.getRoot(),
                                getString(R.string.toast_day_cleared, localizeDay(day)),
                                Snackbar.LENGTH_LONG)
                        .setAction(R.string.action_undo, v -> restorePlans(removedPlans))
                        .show();
            });
        });
    }

    private void restorePlans(List<MealPlanEntity> plans) {
        diskExecutor.execute(() -> {
            // Undo snapshots may name recipes deleted since Clear Day.
            db.mealPlanDao().restoreExistingMealPlans(plans);
            TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    loadMealPlansForDay(currentDay);
                }
            });
        });
    }

    private void openPlannedRecipe(String mealType) {
        if (!isLoadedCurrentDay()) return;
        MealPlanEntity plan = currentDayPlans.get(mealType);
        if (plan == null || plan.getRecipeId() <= 0) {
            openRecipePickerDialog(mealType);
            return;
        }
        Intent intent = new Intent(this, RecipeDetailActivity.class);
        intent.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, plan.getRecipeId());
        startActivity(intent);
    }

    private void loadMealPlansForDay(String day) {
        // Completion callbacks for a day the user left must refresh the
        // selected day instead of invalidating its load.
        if (!day.equals(currentDay)) day = currentDay;
        if (!day.equals(loadedDay) || !weekStartDate.equals(loadedWeek)) { loadedDay = null; loadedWeek = null; }
        final String requestedDay = day;
        final int generation = dayLoadGeneration.incrementAndGet();
        final String targetWeek = weekStartDate;
        diskExecutor.execute(() -> {
            List<MealPlanEntity> plans = db.mealPlanDao().getMealPlansForDay(targetWeek, requestedDay);
            List<MealPlanDao.DayRecipeName> allWeekPlans = db.mealPlanDao().getPlannedDayNames(targetWeek);
            Map<String, Integer> dayFillCounts = new HashMap<>();
            if (allWeekPlans != null) {
                for (MealPlanDao.DayRecipeName wp : allWeekPlans) {
                    if (!wp.recipeName.trim().isEmpty()) {
                        Integer prevObj = dayFillCounts.get(wp.dayOfWeek);
                        int prev = prevObj != null ? prevObj : 0;
                        dayFillCounts.put(wp.dayOfWeek, prev + 1);
                    }
                }
            }
            Map<String, MealPlanEntity> planMap = new HashMap<>();
            Map<String, Integer> mealKcalMap = new HashMap<>();
            Map<String, Integer> mealProtMap = new HashMap<>();
            int totalCal = 0, totalProt = 0, totalCarb = 0, totalFat = 0, totalFiber = 0;

            for (MealPlanEntity p : plans) {
                planMap.put(p.getMealType(), p);
                RecipeEntity r = db.recipeDao().getRecipeByIdDirect(p.getRecipeId());
                if (r != null) {
                    int rCal = safeParseInt(r.getCalories());
                    int rProt = safeParseInt(r.getProtein());
                    mealKcalMap.put(p.getMealType(), rCal);
                    mealProtMap.put(p.getMealType(), rProt);
                    totalCal += rCal;
                    totalProt += rProt;
                    totalCarb += safeParseInt(r.getCarbs());
                    totalFat += safeParseInt(r.getFats());
                    totalFiber += safeParseInt(r.getFiber());
                }
            }

            final int bCalVal = mapGetOrZero(mealKcalMap, "Breakfast");
            final int lCalVal = mapGetOrZero(mealKcalMap, "Lunch");
            final int sCalVal = mapGetOrZero(mealKcalMap, "Snacks");
            final int dCalVal = mapGetOrZero(mealKcalMap, "Dinner");
            final int bProtVal = mapGetOrZero(mealProtMap, "Breakfast");
            final int lProtVal = mapGetOrZero(mealProtMap, "Lunch");
            final int sProtVal = mapGetOrZero(mealProtMap, "Snacks");
            final int dProtVal = mapGetOrZero(mealProtMap, "Dinner");
            final SmartPairingAndSwapUtil.MealSlotPacing pacing =
                    SmartPairingAndSwapUtil.calculateMealSlotPacing(
                            bCalVal, lCalVal, sCalVal, dCalVal,
                            bProtVal, lProtVal, sProtVal, dProtVal);

            final MealPlannerNutritionHelper.NutritionTotals dailyTotals =
                    new MealPlannerNutritionHelper.NutritionTotals(
                            totalCal, totalProt, totalCarb, totalFat, totalFiber);
            final String summary = getString(
                    R.string.daily_nutrition_format,
                    String.valueOf(totalCal),
                    String.valueOf(totalProt),
                    String.valueOf(totalCarb),
                    String.valueOf(totalFat)
            );

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                // Rapid day or week switching must not paint a stale day.
                if (generation != dayLoadGeneration.get()
                        || !requestedDay.equals(currentDay)
                        || !targetWeek.equals(weekStartDate)) return;
                currentDayPlans.clear();
                currentDayPlans.putAll(planMap);
                loadedDay = requestedDay;
                loadedWeek = targetWeek;

                updateDayChipDots(dayFillCounts);
                updateSlotUI("Breakfast", binding.cardBreakfast,
                        binding.tvBreakfastRecipeName, binding.btnPlanBreakfast, bCalVal);
                updateSlotUI("Lunch", binding.cardLunch,
                        binding.tvLunchRecipeName, binding.btnPlanLunch, lCalVal);
                updateSlotUI("Snacks", binding.cardSnacks,
                        binding.tvSnacksRecipeName, binding.btnPlanSnacks, sCalVal);
                updateSlotUI("Dinner", binding.cardDinner,
                        binding.tvDinnerRecipeName, binding.btnPlanDinner, dCalVal);

                binding.tvDailyNutritionSummary.setText(summary);
                lastDailyTotals = dailyTotals;
                updateDailyTargetProgress();
                updateMealSlotPacingUi(pacing);
                restoreDayScrollAfterLayout(requestedDay, targetWeek, generation);
            });
        });
    }

    private void restoreDayScrollAfterLayout(String day, String week, int generation) {
        if (!scrollState.needsRestore(day)) return;
        // Wait for remeasured recipe cards; restoring earlier may clamp against the old content.
        OneShotPreDrawListener.add(binding.mealPlannerScroll, () -> {
            if (isFinishing() || isDestroyed() || generation != dayLoadGeneration.get()
                    || !day.equals(currentDay) || !week.equals(weekStartDate)
                    || !scrollState.needsRestore(day)) return;
            binding.mealPlannerScroll.scrollTo(0, scrollState.positionFor(day));
            scrollState.markRestored(day);
        });
        binding.mealPlannerScroll.postInvalidateOnAnimation();
    }

    private void updateMealSlotPacingUi(SmartPairingAndSwapUtil.MealSlotPacing pacing) {
        if (pacing == null || pacing.totalCal <= 0) {
            binding.mealSlotPacingBar.setVisibility(View.GONE);
            binding.tvDailyPacingSummary.setVisibility(View.GONE);
            binding.tvDailyPacingHint.setVisibility(View.GONE);
            return;
        }
        binding.mealSlotPacingBar.setVisibility(View.VISIBLE);
        binding.tvDailyPacingSummary.setVisibility(View.VISIBLE);
        binding.tvDailyPacingHint.setVisibility(View.VISIBLE);
        binding.mealSlotPacingBar.setPacingPercentages(
                pacing.breakfastPct, pacing.lunchPct, pacing.snacksPct, pacing.dinnerPct);
        String pacingText = getString(
                R.string.meal_pacing_split_format,
                pacing.breakfastPct, pacing.lunchPct, pacing.snacksPct, pacing.dinnerPct);
        binding.tvDailyPacingSummary.setText(pacingText);
        binding.mealSlotPacingBar.setContentDescription(pacingText);

        int hintRes;
        if ("light_morning".equals(pacing.adviceCode)) {
            hintRes = R.string.meal_pacing_hint_light_morning;
        } else if ("heavy_dinner".equals(pacing.adviceCode)) {
            hintRes = R.string.meal_pacing_hint_heavy_dinner;
        } else if ("low_protein_morning".equals(pacing.adviceCode)) {
            hintRes = R.string.meal_pacing_hint_low_protein_morning;
        } else {
            hintRes = R.string.meal_pacing_hint_balanced;
        }
        binding.tvDailyPacingHint.setText(hintRes);
    }

    private int mapGetOrZero(Map<String, Integer> map, String key) {
        Integer value = map.get(key);
        return value != null ? value : 0;
    }

    private int safeParseInt(String val) {
        if (val == null || val.trim().isEmpty()) return 0;
        try {
            return (int) Math.round(Double.parseDouble(val.trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void updateDayChipDots(Map<String, Integer> dayFillCounts) {
        updateSingleDayChip(binding.chipMonday, "Monday", dayFillCounts);
        updateSingleDayChip(binding.chipTuesday, "Tuesday", dayFillCounts);
        updateSingleDayChip(binding.chipWednesday, "Wednesday", dayFillCounts);
        updateSingleDayChip(binding.chipThursday, "Thursday", dayFillCounts);
        updateSingleDayChip(binding.chipFriday, "Friday", dayFillCounts);
        updateSingleDayChip(binding.chipSaturday, "Saturday", dayFillCounts);
        updateSingleDayChip(binding.chipSunday, "Sunday", dayFillCounts);
    }

    private void updateSingleDayChip(com.google.android.material.chip.Chip chip, String dayKey,
                                     Map<String, Integer> dayFillCounts) {
        if (chip == null) return;
        Integer countObj = dayFillCounts.get(dayKey);
        int count = countObj != null ? countObj : 0;
        String dots = UiPolishHelper.formatDayFillDots(count);
        String shortLabel = truncateToGraphemes(localizeDay(dayKey), 3);
        chip.setText(dots.isEmpty() ? shortLabel : shortLabel + " " + dots);
    }

    private String truncateToGraphemes(String text, int maxGraphemes) {
        if (text == null || text.isEmpty()) return "";
        java.text.BreakIterator it = java.text.BreakIterator.getCharacterInstance(Locale.getDefault());
        it.setText(text);
        int count = 0;
        int end = 0;
        while (it.next() != java.text.BreakIterator.DONE) {
            count++;
            end = it.current();
            if (count == maxGraphemes) break;
        }
        return text.substring(0, end);
    }

    private void updateSlotUI(String mealType, View card,
                              TextView tvRecipeName, MaterialButton btnPlan) {
        updateSlotUI(mealType, card, tvRecipeName, btnPlan, 0);
    }

    private void updateSlotUI(String mealType, View card,
                              TextView tvRecipeName, MaterialButton btnPlan, int kcal) {
        MealPlanEntity plan = currentDayPlans.get(mealType);
        String day = localizeDay(currentDay);
        String meal = localizeMealType(mealType);
        if (plan != null && plan.getRecipeName() != null && !plan.getRecipeName().isEmpty()) {
            String label = kcal > 0
                    ? plan.getRecipeName() + " • " + getString(R.string.meal_plan_kcal_badge, kcal)
                    : plan.getRecipeName();
            tvRecipeName.setText(label);
            tvRecipeName.setTextColor(ThemeHelper.resolveColorAttr(this, R.attr.kitchenTextMain));
            card.setBackground(null);
            if (card instanceof com.google.android.material.card.MaterialCardView) {
                com.google.android.material.card.MaterialCardView mcv =
                        (com.google.android.material.card.MaterialCardView) card;
                mcv.setCardBackgroundColor(ThemeHelper.resolveColorAttr(this, R.attr.kitchenSurface));
                mcv.setStrokeWidth(Math.round(UiPolishHelper.dpToPx(this, 1)));
            }
            btnPlan.setText(R.string.action_change);
            btnPlan.setContentDescription(getString(
                    R.string.desc_change_meal_slot, meal, day, plan.getRecipeName()));
            card.setContentDescription(getString(
                    R.string.desc_meal_slot, day, meal, plan.getRecipeName()));
        } else {
            tvRecipeName.setText(R.string.meal_plan_empty_prompt);
            tvRecipeName.setTextColor(ThemeHelper.resolveColorAttr(this, R.attr.kitchenTextSecondary));
            if (card instanceof com.google.android.material.card.MaterialCardView) {
                com.google.android.material.card.MaterialCardView mcv =
                        (com.google.android.material.card.MaterialCardView) card;
                mcv.setStrokeWidth(0);
            }
            card.setBackground(UiPolishHelper.createDashedCardDrawable(
                    ThemeHelper.resolveColorAttr(this, R.attr.kitchenOutline),
                    ThemeHelper.resolveColorAttr(this, R.attr.kitchenSurfaceTonal),
                    UiPolishHelper.dpToPx(this, 16),
                    UiPolishHelper.dpToPx(this, 1.2f)));
            btnPlan.setText(R.string.action_plan_plus);
            btnPlan.setContentDescription(getString(
                    R.string.desc_plan_meal_slot, meal, day));
            card.setContentDescription(getString(
                    R.string.desc_meal_slot, day, meal,
                    getString(R.string.label_no_meal_planned)));
        }
    }

    private void openRecipePickerDialog(String mealType) {
        if (!isLoadedCurrentDay()) return;
        final String targetDay = currentDay;
        diskExecutor.execute(() -> {
            List<RecipeEntity> recipes = db.recipeDao().getAllRecipesList();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (recipes.isEmpty()) {
                    Toast.makeText(this, R.string.toast_no_recipes_add_first, Toast.LENGTH_SHORT).show();
                    return;
                }

                float density = getResources().getDisplayMetrics().density;
                int pad = (int) (24 * density);

                LinearLayout container = new LinearLayout(this);
                container.setOrientation(LinearLayout.VERTICAL);
                container.setPadding(pad, pad / 2, pad, 0);

                TextInputLayout searchLayout = new TextInputLayout(
                        this, null, com.google.android.material.R.attr.textInputOutlinedStyle);
                searchLayout.setHint(getString(R.string.hint_filter_recipes));
                searchLayout.setBoxCornerRadii(12 * density, 12 * density, 12 * density, 12 * density);
                TextInputEditText searchInput = new TextInputEditText(searchLayout.getContext());
                searchInput.setSingleLine(true);
                searchLayout.addView(searchInput);
                container.addView(searchLayout);

                TextView emptyMatches = new TextView(this);
                emptyMatches.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                emptyMatches.setText(R.string.empty_picker_matches);
                emptyMatches.setTextColor(ThemeHelper.resolveColorAttr(this, R.attr.kitchenTextSecondary));
                emptyMatches.setPadding(4, (int) (16 * density), 4, (int) (12 * density));
                emptyMatches.setVisibility(View.GONE);
                container.addView(emptyMatches);

                List<RecipeEntity> visibleRecipes = new ArrayList<>(recipes);
                List<String> visibleLabels = new ArrayList<>();
                for (RecipeEntity r : visibleRecipes) {
                    visibleLabels.add(r.getName() + " (" + RecipeAdapter.localizeCategory(this, r.getCategory()) + ")");
                }

                ArrayAdapter<String> adapter = new ArrayAdapter<>(
                        this, android.R.layout.simple_list_item_1, visibleLabels);
                ListView listView = new ListView(this);
                listView.setAdapter(adapter);
                LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, (int) (300 * density));
                listParams.topMargin = (int) (8 * density);
                container.addView(listView, listParams);

                AlertDialog pickerDialog = new MaterialAlertDialogBuilder(this)
                        .setTitle(getString(R.string.dialog_select_recipe_slot, localizeDay(targetDay), localizeMealType(mealType)))
                        .setView(container)
                        .setNeutralButton(R.string.action_clear_meal_plan, (d, w) -> clearMealSlot(targetDay, mealType))
                        .setNegativeButton(R.string.action_cancel, null)
                        .create();

                listView.setOnItemClickListener((parent, view, position, id) -> {
                    if (position >= 0 && position < visibleRecipes.size()) {
                        assignRecipeToSlot(targetDay, mealType, visibleRecipes.get(position));
                        pickerDialog.dismiss();
                    }
                });

                searchInput.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void afterTextChanged(Editable s) {}

                    @Override
                    public void onTextChanged(CharSequence s, int start, int before, int count) {
                        String q = s != null ? s.toString().trim().toLowerCase(Locale.getDefault()) : "";
                        visibleRecipes.clear();
                        visibleLabels.clear();
                        for (RecipeEntity r : recipes) {
                            String localizedCat = RecipeAdapter.localizeCategory(MealPlannerActivity.this, r.getCategory());
                            String nameLower = r.getName() != null ? r.getName().toLowerCase(Locale.getDefault()) : "";
                            String catLower = localizedCat.toLowerCase(Locale.getDefault());
                            if (q.isEmpty() || nameLower.contains(q) || catLower.contains(q)) {
                                visibleRecipes.add(r);
                                visibleLabels.add(r.getName() + " (" + localizedCat + ")");
                            }
                        }
                        adapter.notifyDataSetChanged();
                        boolean hasMatches = !visibleRecipes.isEmpty();
                        listView.setVisibility(hasMatches ? View.VISIBLE : View.GONE);
                        emptyMatches.setVisibility(hasMatches ? View.GONE : View.VISIBLE);
                    }
                });

                pickerDialog.show();
            });
        });
    }

    private void openCopyDayDialog() {
        if (!isLoadedCurrentDay()) return;
        if (currentDayPlans.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_meals_to_copy, Toast.LENGTH_SHORT).show();
            return;
        }
        final String sourceDay = currentDay;
        final List<String> targetDays = new ArrayList<>();
        final List<String> targetLabels = new ArrayList<>();
        for (String day : CANONICAL_DAYS) {
            if (!day.equalsIgnoreCase(sourceDay)) {
                targetDays.add(day);
                targetLabels.add(localizeDay(day));
            }
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.dialog_copy_day_title, localizeDay(sourceDay)))
                .setItems(targetLabels.toArray(new CharSequence[0]), (dialog, which) ->
                        copyDayMealsToTarget(sourceDay, targetDays.get(which)))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void copyDayMealsToTarget(String sourceDay, String targetDay) {
        final String targetWeek = weekStartDate;
        diskExecutor.execute(() -> {
            db.runInTransaction(() -> {
                List<MealPlanEntity> sourcePlans = db.mealPlanDao().getMealPlansForDay(targetWeek, sourceDay);
                String[] canonicalMeals = new String[]{"Breakfast", "Lunch", "Snacks", "Dinner"};
                Map<String, MealPlanEntity> byMeal = new HashMap<>();
                for (MealPlanEntity plan : sourcePlans) {
                    if (plan.getMealType() != null) {
                        byMeal.put(plan.getMealType().toLowerCase(Locale.ROOT), plan);
                    }
                }
                for (String mealType : canonicalMeals) {
                    MealPlanEntity sourcePlan = byMeal.get(mealType.toLowerCase(Locale.ROOT));
                    if (sourcePlan == null) { db.mealPlanDao().deleteMealPlan(targetWeek, targetDay, mealType); } else {
                        db.mealPlanDao().insertOrUpdateMealPlan(new MealPlanEntity(
                                targetWeek, targetDay, mealType,
                                sourcePlan.getRecipeId(), sourcePlan.getRecipeName()));
                    }
                }
            });
            TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(this,
                            getString(R.string.toast_day_plan_copied, localizeDay(sourceDay), localizeDay(targetDay)),
                            Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void openCopyPreviousWeekDialog() {
        final String sourceWeek = MealPlanWeekUtil.getPreviousWeekStartDate();
        final String destinationWeek = weekStartDate;
        diskExecutor.execute(() -> {
            List<MealPlanEntity> sourcePlans = db.mealPlanDao().getMealPlansForWeek(sourceWeek);
            List<MealPlanEntity> destinationPlans = db.mealPlanDao().getMealPlansForWeek(destinationWeek);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (sourcePlans.isEmpty()) {
                    Toast.makeText(this, R.string.toast_no_meals_to_copy, Toast.LENGTH_SHORT).show();
                    return;
                }
                showCopyPreviousWeekPreview(sourceWeek, destinationWeek, sourcePlans, destinationPlans);
            });
        });
    }

    private void showCopyPreviousWeekPreview(
            String sourceWeek,
            String destinationWeek,
            List<MealPlanEntity> sourcePlans,
            List<MealPlanEntity> destinationPlans
    ) {
        Map<String, MealPlanEntity> destinationBySlot = new HashMap<>();
        for (MealPlanEntity plan : destinationPlans) {
            destinationBySlot.put(plan.getDayOfWeek() + '\u0000' + plan.getMealType(), plan);
        }

        int conflicts = countConflicts(sourcePlans, destinationBySlot);
        StringBuilder preview = new StringBuilder(getString(
                R.string.dialog_copy_week_summary,
                sourcePlans.size(),
                conflicts,
                sourcePlans.size() - conflicts
        ));
        for (MealPlanEntity source : sourcePlans) {
            String slotKey = source.getDayOfWeek() + '\u0000' + source.getMealType();
            MealPlanEntity existing = destinationBySlot.get(slotKey);
            preview.append("\n\n");
            if (existing == null) {
                preview.append(getString(
                        R.string.dialog_copy_week_entry,
                        localizeDay(source.getDayOfWeek()),
                        localizeMealType(source.getMealType()),
                        source.getRecipeName()
                ));
            } else {
                preview.append(getString(
                        R.string.dialog_copy_week_conflict,
                        localizeDay(source.getDayOfWeek()),
                        localizeMealType(source.getMealType()),
                        existing.getRecipeName(),
                        source.getRecipeName()
                ));
            }
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_copy_week_title)
                .setMessage(preview)
                .setPositiveButton(
                        conflicts == 0 ? R.string.action_copy_week : R.string.action_copy_to_empty_slots,
                        (d, w) -> executeCopyPreviousWeek(
                                sourceWeek, destinationWeek, sourcePlans, destinationPlans, false))
                .setNegativeButton(R.string.action_cancel, null);
        if (conflicts > 0) {
            builder.setNeutralButton(R.string.action_overwrite_meals,
                    (d, w) -> executeCopyPreviousWeek(
                            sourceWeek, destinationWeek, sourcePlans, destinationPlans, true));
        }
        builder.show();
    }

    private int countConflicts(
            List<MealPlanEntity> sourcePlans,
            Map<String, MealPlanEntity> destinationBySlot
    ) {
        int count = 0;
        for (MealPlanEntity source : sourcePlans) {
            if (destinationBySlot.containsKey(source.getDayOfWeek() + '\u0000' + source.getMealType())) {
                count++;
            }
        }
        return count;
    }

    private void executeCopyPreviousWeek(
            String sourceWeek,
            String destinationWeek,
            List<MealPlanEntity> sourceSnapshot,
            List<MealPlanEntity> destinationSnapshot,
            boolean overwriteExisting
    ) {
        diskExecutor.execute(() -> {
            final MealPlanCopyUtil.CopyPlan[] copyPlan = new MealPlanCopyUtil.CopyPlan[1];
            final boolean[] stalePreview = {false};
            db.runInTransaction(() -> {
                List<MealPlanEntity> latestSource = db.mealPlanDao().getMealPlansForWeek(sourceWeek);
                List<MealPlanEntity> latestDestination = db.mealPlanDao().getMealPlansForWeek(destinationWeek);
                if (!MealPlanCopyUtil.samePlans(sourceSnapshot, latestSource)
                        || !MealPlanCopyUtil.samePlans(destinationSnapshot, latestDestination)) {
                    stalePreview[0] = true;
                    return;
                }
                copyPlan[0] = MealPlanCopyUtil.createCopyPlan(
                        latestSource, latestDestination, destinationWeek, overwriteExisting);
                db.mealPlanDao().restoreExistingMealPlans(copyPlan[0].getPlansToCopy());
            });

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (stalePreview[0]) {
                    Toast.makeText(this, R.string.toast_copy_week_preview_stale, Toast.LENGTH_SHORT).show();
                    openCopyPreviousWeekDialog();
                    return;
                }
                List<MealPlanEntity> copiedPlans = copyPlan[0].getPlansToCopy();
                if (copiedPlans.isEmpty()) {
                    Toast.makeText(this, R.string.toast_week_copy_unchanged, Toast.LENGTH_SHORT).show();
                    return;
                }
                TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
                loadMealPlansForDay(currentDay);
                Snackbar.make(
                        binding.getRoot(),
                        getString(R.string.toast_week_copy_complete, copiedPlans.size()),
                        Snackbar.LENGTH_LONG
                ).setAction(R.string.action_undo, v -> undoWeekCopy(destinationWeek, copyPlan[0])).show();
            });
        });
    }

    private void undoWeekCopy(String destinationWeek, MealPlanCopyUtil.CopyPlan copyPlan) {
        diskExecutor.execute(() -> {
            db.runInTransaction(() -> {
                List<MealPlanEntity> currentDestination =
                        db.mealPlanDao().getMealPlansForWeek(destinationWeek);
                List<MealPlanCopyUtil.UndoChange> changes =
                        MealPlanCopyUtil.getUndoChanges(copyPlan, currentDestination);
                for (MealPlanCopyUtil.UndoChange change : changes) {
                    MealPlanEntity previous = change.getPreviousPlan();
                    if (previous == null) {
                        db.mealPlanDao().deleteMealPlan(
                                destinationWeek, change.getDayOfWeek(), change.getMealType());
                    } else {
                        MealPlanEntity restored = new MealPlanEntity(
                                destinationWeek,
                                previous.getDayOfWeek(),
                                previous.getMealType(),
                                previous.getRecipeId(),
                                previous.getRecipeName()
                        );
                        restored.setId(previous.getId());
                        if (!db.mealPlanDao().insertIfRecipeExists(restored)) {
                            db.mealPlanDao().deleteMealPlan(
                                    destinationWeek, change.getDayOfWeek(), change.getMealType());
                        }
                    }
                }
            });
            TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    loadMealPlansForDay(currentDay);
                }
            });
        });
    }

    /** Issue #204: Lists saved weekly templates and offers to save the current week as one. */
    private void openWeeklyTemplatesDialog() {
        diskExecutor.execute(() -> {
            List<WeeklyMealTemplateStore.Template> templates = WeeklyMealTemplateStore.list(this);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.action_weekly_templates)
                        .setPositiveButton(R.string.action_save_week_template, (d, w) -> prepareSaveTemplate())
                        .setNegativeButton(R.string.action_close, null);
                if (templates.isEmpty()) {
                    builder.setMessage(R.string.empty_weekly_templates);
                } else {
                    CharSequence[] labels = new CharSequence[templates.size()];
                    for (int i = 0; i < labels.length; i++) {
                        labels[i] = templates.get(i).name + " (" + describeMealCount(templates.get(i)) + ")";
                    }
                    builder.setItems(labels, (d, which) -> showTemplateActions(templates.get(which)));
                }
                builder.show();
            });
        });
    }

    private String describeMealCount(WeeklyMealTemplateStore.Template template) {
        int count = template.slots.size();
        return getResources().getQuantityString(R.plurals.weekly_template_meals, count, count);
    }

    private void showTemplateActions(WeeklyMealTemplateStore.Template template) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(template.name)
                .setMessage(describeMealCount(template))
                .setPositiveButton(R.string.action_apply, (d, w) -> confirmApplyTemplate(template))
                .setNeutralButton(R.string.action_delete, (d, w) -> confirmDeleteTemplate(template))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void prepareSaveTemplate() {
        final String sourceWeek = weekStartDate;
        diskExecutor.execute(() -> {
            List<MealPlanEntity> plans = db.mealPlanDao().getMealPlansForWeek(sourceWeek);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (plans.isEmpty()) {
                    Toast.makeText(this, R.string.toast_no_meals_planned_week, Toast.LENGTH_SHORT).show();
                    return;
                }
                showTemplateNameDialog(plans);
            });
        });
    }

    private void showTemplateNameDialog(List<MealPlanEntity> plans) {
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(this);
        container.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout nameLayout = new TextInputLayout(
                this, null, com.google.android.material.R.attr.textInputOutlinedStyle);
        nameLayout.setHint(getString(R.string.hint_template_name));
        TextInputEditText nameInput = new TextInputEditText(nameLayout.getContext());
        nameInput.setSingleLine(true);
        nameInput.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(WeeklyMealTemplateStore.MAX_NAME_LENGTH)});
        nameLayout.addView(nameInput);
        container.addView(nameLayout, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_save_week_template)
                .setView(container)
                .setPositiveButton(R.string.action_save, null)
                .setNegativeButton(R.string.action_cancel, null)
                .create();
        // Set after show() so an empty name keeps the dialog open.
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = nameInput.getText() != null ? nameInput.getText().toString().trim() : "";
            if (name.isEmpty()) {
                nameLayout.setError(getString(R.string.error_template_name_required));
                return;
            }
            dialog.dismiss();
            saveTemplate(name, plans, false);
        }));
        dialog.show();
    }

    private void saveTemplate(String name, List<MealPlanEntity> plans, boolean replaceExisting) {
        diskExecutor.execute(() -> {
            boolean nameTaken = !replaceExisting && WeeklyMealTemplateStore.exists(this, name);
            boolean saved = !nameTaken && WeeklyMealTemplateStore.save(this, name, plans);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (nameTaken) {
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(R.string.action_save_week_template)
                            .setMessage(getString(R.string.dialog_replace_template_message, name))
                            .setPositiveButton(R.string.action_replace_template,
                                    (d, w) -> saveTemplate(name, plans, true))
                            .setNegativeButton(R.string.action_cancel, null)
                            .show();
                } else {
                    Toast.makeText(this, saved
                            ? getString(R.string.toast_template_saved, name)
                            : getString(R.string.toast_no_meals_planned_week), Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void confirmDeleteTemplate(WeeklyMealTemplateStore.Template template) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(template.name)
                .setMessage(R.string.dialog_delete_template_message)
                .setPositiveButton(R.string.action_delete, (d, w) -> diskExecutor.execute(() -> {
                    WeeklyMealTemplateStore.delete(this, template.name);
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, getString(R.string.toast_template_deleted, template.name),
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                }))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void confirmApplyTemplate(WeeklyMealTemplateStore.Template template) {
        final String destinationWeek = weekStartDate;
        diskExecutor.execute(() -> {
            int plannedCount = db.mealPlanDao().getMealPlansForWeek(destinationWeek).size();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (plannedCount == 0) {
                    applyTemplate(template, destinationWeek);
                    return;
                }
                new MaterialAlertDialogBuilder(this)
                        .setTitle(template.name)
                        .setMessage(getResources().getQuantityString(
                                R.plurals.dialog_apply_template_conflict, plannedCount, plannedCount))
                        .setPositiveButton(R.string.action_replace_template,
                                (d, w) -> applyTemplate(template, destinationWeek))
                        .setNegativeButton(R.string.action_cancel, null)
                        .show();
            });
        });
    }

    private void applyTemplate(WeeklyMealTemplateStore.Template template, String destinationWeek) {
        diskExecutor.execute(() -> {
            WeeklyMealTemplateStore.ResolvedWeek resolved = WeeklyMealTemplateStore.resolve(
                    template, db.recipeDao().getAllRecipesList(), destinationWeek);
            List<MealPlanEntity> previousPlans = new ArrayList<>();
            if (!resolved.plans.isEmpty()) {
                db.runInTransaction(() -> {
                    previousPlans.addAll(db.mealPlanDao().getMealPlansForWeek(destinationWeek));
                    db.mealPlanDao().replaceWeekWithExistingPlans(destinationWeek, resolved.plans);
                });
                TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (resolved.plans.isEmpty()) {
                    Toast.makeText(this, R.string.toast_template_recipes_deleted, Toast.LENGTH_LONG).show();
                    return;
                }
                loadMealPlansForDay(currentDay);
                String message = resolved.skippedCount == 0
                        ? getString(R.string.toast_template_applied, template.name)
                        : getResources().getQuantityString(R.plurals.toast_template_applied_skipped,
                                resolved.skippedCount, resolved.skippedCount, template.name);
                Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG)
                        .setAction(R.string.action_undo, v -> undoApplyTemplate(destinationWeek, previousPlans))
                        .show();
            });
        });
    }

    private void undoApplyTemplate(String destinationWeek, List<MealPlanEntity> previousPlans) {
        diskExecutor.execute(() -> {
            db.mealPlanDao().replaceWeekWithExistingPlans(destinationWeek, previousPlans);
            TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    loadMealPlansForDay(currentDay);
                }
            });
        });
    }

    private void assignRecipeToSlot(String day, String mealType, RecipeEntity recipe) {
        final String targetWeek = weekStartDate;
        diskExecutor.execute(() -> {
            MealPlanEntity plan = new MealPlanEntity(targetWeek, day, mealType, recipe.getId(), recipe.getName());
            if (!db.mealPlanDao().insertIfRecipeExists(plan)) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, R.string.toast_recipe_not_found, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }
            TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(this,
                            getString(R.string.toast_meal_planned, recipe.getName(), localizeDay(day), localizeMealType(mealType)),
                            Toast.LENGTH_SHORT).show();
                    loadMealPlansForDay(currentDay);
                }
            });
        });
    }

    private void clearMealSlot(String day, String mealType) {
        final String targetWeek = weekStartDate;
        final MealPlanEntity removedPlan = currentDayPlans.get(mealType);
        diskExecutor.execute(() -> {
            db.mealPlanDao().deleteMealPlan(targetWeek, day, mealType);
            TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    loadMealPlansForDay(currentDay);
                    if (removedPlan != null && removedPlan.getRecipeId() > 0) {
                        Snackbar.make(
                                binding.getRoot(),
                                getString(R.string.toast_meal_cleared_undo, localizeMealType(mealType), localizeDay(day)),
                                Snackbar.LENGTH_LONG
                        ).setAction(R.string.action_undo, v -> diskExecutor.execute(() -> {
                            db.mealPlanDao().insertIfRecipeExists(removedPlan);
                            TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
                            runOnUiThread(() -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    loadMealPlansForDay(currentDay);
                                }
                            });
                        })).show();
                    } else {
                        Toast.makeText(this,
                                getString(R.string.toast_meal_cleared, localizeDay(day), localizeMealType(mealType)),
                                Toast.LENGTH_SHORT).show();
                    }
                }
            });
        });
    }

    /**
     * Adds target progress and a set targets button inside the existing
     * daily nutrition card, keeping its look. Views are built in code so
     * the layout file stays untouched.
     */
    private void setupDailyTargetsCard() {
        binding.btnSetDailyTargets.setOnClickListener(v -> showDailyTargetsDialog());
        updateDailyTargetProgress();
    }

    private void updateDailyTargetProgress() {
        MealPlannerNutritionHelper.DailyTargets targets =
                MealPlannerNutritionHelper.loadTargets(this);
        MealPlannerNutritionHelper.NutritionTotals totals = lastDailyTotals;

        int calPct = MealPlannerNutritionHelper.percentOf(totals.calories, targets.calories);
        int proPct = MealPlannerNutritionHelper.percentOf(totals.protein, targets.protein);
        int carbPct = MealPlannerNutritionHelper.percentOf(totals.carbs, targets.carbs);
        int fatPct = MealPlannerNutritionHelper.percentOf(totals.fats, targets.fats);
        int fibPct = MealPlannerNutritionHelper.percentOf(totals.fiber, targets.fiber);

        String caloriesText = getString(R.string.planner_calories_format,
                Math.round(totals.calories), targets.calories, calPct);
        binding.tvDailyNutritionSummary.setText(caloriesText);

        String macrosText = getString(R.string.planner_macros_format,
                Math.round(totals.protein), targets.protein, proPct,
                Math.round(totals.carbs), targets.carbs, carbPct,
                Math.round(totals.fats), targets.fats, fatPct,
                Math.round(totals.fiber), targets.fiber, fibPct);

        binding.tvDailyTargetProgress.setText(macrosText);
        binding.tvDailyTargetProgress.setContentDescription(caloriesText + " " + macrosText);
    }

    private void showDailyTargetsDialog() {
        MealPlannerNutritionHelper.DailyTargets current =
                MealPlannerNutritionHelper.loadTargets(this);
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (24 * density);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, (int) (8 * density), pad, (int) (8 * density));

        TextView message = new TextView(this);
        message.setText(R.string.planner_targets_message);
        androidx.core.widget.TextViewCompat.setTextAppearance(message, R.style.TextAppearance_Annapurna_DialogBody);
        message.setPadding(0, 0, 0, pad / 2);
        box.addView(message);

        EditText edtCalories = makeTargetInput(R.string.planner_target_calories_hint, current.calories);
        EditText edtProtein = makeTargetInput(R.string.planner_target_protein_hint, current.protein);
        EditText edtCarbs = makeTargetInput(R.string.planner_target_carbs_hint, current.carbs);
        EditText edtFats = makeTargetInput(R.string.planner_target_fats_hint, current.fats);
        EditText edtFiber = makeTargetInput(R.string.planner_target_fiber_hint, current.fiber);
        box.addView(DialogUi.label(this, getString(R.string.planner_target_calories_hint))); box.addView(edtCalories);
        box.addView(DialogUi.label(this, getString(R.string.planner_target_protein_hint))); box.addView(edtProtein);
        box.addView(DialogUi.label(this, getString(R.string.planner_target_carbs_hint))); box.addView(edtCarbs);
        box.addView(DialogUi.label(this, getString(R.string.planner_target_fats_hint))); box.addView(edtFats);
        box.addView(DialogUi.label(this, getString(R.string.planner_target_fiber_hint))); box.addView(edtFiber);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.planner_targets_title)
                .setView(scroll)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    MealPlannerNutritionHelper.DailyTargets entered =
                            new MealPlannerNutritionHelper.DailyTargets(
                                    parseTargetInput(edtCalories),
                                    parseTargetInput(edtProtein),
                                    parseTargetInput(edtCarbs),
                                    parseTargetInput(edtFats),
                                    parseTargetInput(edtFiber));
                    if (!MealPlannerNutritionHelper.saveTargets(this, entered)) {
                        Toast.makeText(this, R.string.planner_targets_invalid,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    updateDailyTargetProgress();
                    Toast.makeText(this, R.string.planner_targets_saved,
                            Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton(R.string.planner_targets_use_defaults, (d, w) -> {
                    MealPlannerNutritionHelper.saveTargets(
                            this, MealPlannerNutritionHelper.defaultTargets());
                    updateDailyTargetProgress();
                    Toast.makeText(this, R.string.planner_targets_saved,
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private EditText makeTargetInput(int hintRes, int value) {
        EditText edit = DialogUi.input(this, getString(hintRes), String.valueOf(value), InputType.TYPE_CLASS_NUMBER);
        edit.setInputType(InputType.TYPE_CLASS_NUMBER);
        edit.setHint(hintRes);
        edit.setText(String.valueOf(value));
        edit.setSelection(edit.getText().length());
        edit.setMinHeight((int) (48 * getResources().getDisplayMetrics().density));
        return edit;
    }

    private static int parseTargetInput(EditText edit) {
        String raw = edit.getText() == null ? "" : edit.getText().toString().trim();
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void generateGroceryListFromWeekPlan() {
        if (!groceryGenerateInFlight.compareAndSet(false, true)) return;
        final String targetWeek = weekStartDate;
        diskExecutor.execute(() -> {
            try {
                List<MealPlanEntity> allPlans = db.mealPlanDao().getMealPlansForWeek(targetWeek);
                if (allPlans.isEmpty()) {
                    groceryGenerateInFlight.set(false);
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, R.string.toast_no_meals_planned_week, Toast.LENGTH_SHORT).show();
                        }
                    });
                    return;
                }

                List<GroceryItemEntity> rawItems = new ArrayList<>();
                for (MealPlanEntity plan : allPlans) {
                    RecipeEntity r = db.recipeDao().getRecipeByIdDirect(plan.getRecipeId());
                    if (r != null && r.getIngredients() != null && !r.getIngredients().trim().isEmpty()) {
                        String source = plan.getRecipeName() + " (" + localizeDay(plan.getDayOfWeek()) + ")";
                        for (String clean : RecipeScalerUtil.parseIngredientLines(r.getIngredients())) {
                            if (!clean.isEmpty()) {
                                rawItems.add(new GroceryItemEntity(clean, source));
                            }
                        }
                    }
                }

                if (rawItems.isEmpty()) {
                    groceryGenerateInFlight.set(false);
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, R.string.toast_no_ingredients_to_add, Toast.LENGTH_SHORT).show();
                        }
                    });
                    return;
                }

                List<GroceryItemEntity> existingGroceryItems = db.groceryDao().getAllGroceryItemsList();
                List<PantryItemEntity> availablePantryItems = db.pantryDao().getAvailablePantryItemsList();
                List<GroceryGroupingHelper.WeekGroceryCandidate> candidates =
                        GroceryGroupingHelper.prepareWeekGroceryCandidates(
                                rawItems, existingGroceryItems, availablePantryItems);

                if (candidates.isEmpty()) {
                    groceryGenerateInFlight.set(false);
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, R.string.toast_no_ingredients_to_add, Toast.LENGTH_SHORT).show();
                        }
                    });
                    return;
                }

                final int combinedDuplicates = Math.max(0, rawItems.size() - candidates.size());
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        groceryGenerateInFlight.set(false);
                        return;
                    }
                    showWeekGrocerySelectionDialog(candidates, combinedDuplicates);
                });
            } catch (RuntimeException e) {
                groceryGenerateInFlight.set(false);
            }
        });
    }

    private void showWeekGrocerySelectionDialog(
            List<GroceryGroupingHelper.WeekGroceryCandidate> candidates,
            int combinedDuplicates) {
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density);
        int smallPad = (int) (8 * density);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, smallPad, pad, 0);

        TextView hintView = new TextView(this);
        hintView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        hintView.setPadding(0, 0, 0, smallPad);
        if (combinedDuplicates > 0) {
            hintView.setText(getResources().getQuantityString(
                    R.plurals.dialog_week_grocery_dedup_hint, combinedDuplicates, combinedDuplicates));
        } else {
            hintView.setText(R.string.dialog_week_grocery_hint);
        }
        container.addView(hintView);

        String[] editableNames = new String[candidates.size()];
        boolean[] checked = new boolean[candidates.size()];

        for (int i = 0; i < candidates.size(); i++) {
            final int index = i;
            GroceryGroupingHelper.WeekGroceryCandidate candidate = candidates.get(i);
            editableNames[i] = candidate.name;
            checked[i] = candidate.defaultChecked;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            CheckBox checkBox = new CheckBox(this);
            checkBox.setChecked(checked[i]);
            checkBox.setText(formatWeekCandidateLabel(candidate, editableNames[i]));
            checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> checked[index] = isChecked);
            LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(checkBox, checkParams);

            MaterialButton editButton = new MaterialButton(
                    this, null, androidx.appcompat.R.attr.borderlessButtonStyle);
            editButton.setText(R.string.action_edit);
            editButton.setOnClickListener(v -> showEditWeekIngredientDialog(
                    editableNames[index],
                    updated -> {
                        editableNames[index] = updated;
                        checked[index] = true;
                        checkBox.setChecked(true);
                        checkBox.setText(formatWeekCandidateLabel(candidate, updated));
                    }));
            row.addView(editButton);

            container.addView(row);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.addView(container);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_select_grocery_ingredients_title)
                .setView(scroll)
                .setPositiveButton(R.string.action_add_selected, (dialog, which) -> {
                    List<GroceryItemEntity> selectedItems = new ArrayList<>();
                    for (int i = 0; i < candidates.size(); i++) {
                        if (checked[i]) {
                            String name = editableNames[i] == null ? "" : editableNames[i].trim();
                            if (!name.isEmpty()) {
                                selectedItems.add(new GroceryItemEntity(name, candidates.get(i).source));
                            }
                        }
                    }
                    if (selectedItems.isEmpty()) {
                        groceryGenerateInFlight.set(false);
                        Toast.makeText(this, R.string.toast_no_ingredients_selected, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    insertWeekGrocerySelection(selectedItems);
                })
                .setNegativeButton(R.string.action_cancel,
                        (dialog, which) -> groceryGenerateInFlight.set(false))
                .setOnCancelListener(dialog -> groceryGenerateInFlight.set(false))
                .show();
    }

    private String formatWeekCandidateLabel(
            GroceryGroupingHelper.WeekGroceryCandidate candidate,
            String displayName) {
        String baseLabel = displayName;
        if (candidate.mergedOccurrenceCount > 1) {
            baseLabel = getResources().getQuantityString(
                    R.plurals.label_ingredient_merged_meals_plurals,
                    candidate.mergedOccurrenceCount,
                    displayName,
                    candidate.mergedOccurrenceCount);
        }
        switch (candidate.status) {
            case ON_LIST:
                if (candidate.matchedDetail != null && !candidate.matchedDetail.isEmpty()) {
                    return getString(R.string.label_ingredient_on_grocery_merge_format,
                            baseLabel, candidate.matchedDetail);
                }
                return getString(R.string.label_ingredient_on_grocery_format, baseLabel);
            case IN_PANTRY:
                return getString(R.string.label_ingredient_in_pantry_format, baseLabel);
            case UNCERTAIN_PANTRY:
                return getString(R.string.label_ingredient_maybe_in_pantry_format,
                        baseLabel, candidate.matchedDetail != null ? candidate.matchedDetail : "");
            case NEW:
            default:
                return baseLabel;
        }
    }

    private interface OnIngredientEditedListener {
        void onEdited(String updatedName);
    }

    private void showEditWeekIngredientDialog(
            String currentName,
            OnIngredientEditedListener listener) {
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density);

        TextInputLayout inputLayout = new TextInputLayout(this);
        inputLayout.setHint(getString(R.string.hint_ingredient_quantity_name));
        TextInputEditText editText = new TextInputEditText(this);
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editText.setText(currentName);
        if (currentName != null) {
            editText.setSelection(currentName.length());
        }
        inputLayout.addView(editText);

        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setPadding(pad, pad / 2, pad, 0);
        wrapper.addView(inputLayout);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_edit_ingredient_title)
                .setView(wrapper)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    String updated = editText.getText() == null
                            ? "" : editText.getText().toString().trim();
                    if (!updated.isEmpty()) {
                        listener.onEdited(updated);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void insertWeekGrocerySelection(List<GroceryItemEntity> selectedItems) {
        diskExecutor.execute(() -> {
            try {
                GroceryRepository.AddResult addResult =
                        new GroceryRepository(db).addOrMerge(selectedItems);

                final int addedCount = addResult.changedCount();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    String message = getResources().getQuantityString(
                            R.plurals.dialog_grocery_generated_plurals, addedCount, addedCount);
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(R.string.dialog_grocery_generated_title)
                            .setMessage(message)
                            .setPositiveButton(R.string.action_view_grocery_list, (dialog, which) ->
                                    startActivity(new Intent(this, GroceryListActivity.class)))
                            .setNegativeButton(R.string.action_ok, null)
                            .show();
                });
            } finally {
                groceryGenerateInFlight.set(false);
            }
        });
    }

    private void showShareMealPlanDialog() {
        String localizedDay = localizeDay(currentDay);
        CharSequence[] options = new CharSequence[]{
                getString(R.string.option_share_selected_day, localizedDay),
                getString(R.string.option_share_full_week)
        };

        DialogUi.showOptions(this, getString(R.string.dialog_share_meal_plan_title), options, which -> { if (which == 0) { shareSelectedDayMealPlan(); } else { shareWeeklyMealPlan(); } });
    }

    private final MealPlanFormatterUtil.LocalizationProvider shareLocalizer =
            new MealPlanFormatterUtil.LocalizationProvider() {
                @Override
                public String localizeDay(String canonicalDay) {
                    return MealPlannerActivity.this.localizeDay(canonicalDay);
                }

                @Override
                public String localizeMealType(String canonicalMealType) {
                    return MealPlannerActivity.this.localizeMealType(canonicalMealType);
                }
            };

    private void shareSelectedDayMealPlan() {
        final String dayToShare = currentDay;
        diskExecutor.execute(() -> {
            List<MealPlanEntity> dayPlans = db.mealPlanDao().getMealPlansForDay(weekStartDate, dayToShare);
            String localizedDay = localizeDay(dayToShare);
            String formatted = MealPlanFormatterUtil.formatSingleDayPlan(
                    getString(R.string.day_meal_schedule, localizedDay),
                    dayPlans,
                    getString(R.string.label_flexible_rest),
                    getString(R.string.share_meal_plan_footer),
                    shareLocalizer
            );
            if (formatted.isEmpty()) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, R.string.toast_no_meals_to_share, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("text/plain");
                shareIntent.putExtra(Intent.EXTRA_TEXT, formatted);
                startActivity(Intent.createChooser(shareIntent,
                        getString(R.string.share_day_meal_plan_chooser, localizedDay)));
            });
        });
    }

    private void shareWeeklyMealPlan() {
        diskExecutor.execute(() -> {
            List<MealPlanEntity> plans = db.mealPlanDao().getMealPlansForWeek(weekStartDate);
            String formatted = MealPlanFormatterUtil.formatWeeklyPlan(
                    getString(R.string.title_meal_planner),
                    CANONICAL_DAYS,
                    plans,
                    getString(R.string.label_flexible_rest),
                    getString(R.string.share_meal_plan_footer),
                    shareLocalizer
            );
            if (formatted.isEmpty()) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, R.string.toast_no_meals_to_share, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("text/plain");
                shareIntent.putExtra(Intent.EXTRA_TEXT, formatted);
                startActivity(Intent.createChooser(shareIntent, getString(R.string.share_meal_plan_chooser)));
            });
        });
    }

    private String localizeDay(String canonicalDay) {
        if ("Monday".equalsIgnoreCase(canonicalDay)) return getString(R.string.day_monday);
        if ("Tuesday".equalsIgnoreCase(canonicalDay)) return getString(R.string.day_tuesday);
        if ("Wednesday".equalsIgnoreCase(canonicalDay)) return getString(R.string.day_wednesday);
        if ("Thursday".equalsIgnoreCase(canonicalDay)) return getString(R.string.day_thursday);
        if ("Friday".equalsIgnoreCase(canonicalDay)) return getString(R.string.day_friday);
        if ("Saturday".equalsIgnoreCase(canonicalDay)) return getString(R.string.day_saturday);
        if ("Sunday".equalsIgnoreCase(canonicalDay)) return getString(R.string.day_sunday);
        return canonicalDay;
    }

    private String localizeMealType(String canonicalMeal) {
        if ("Breakfast".equalsIgnoreCase(canonicalMeal)) return getString(R.string.meal_breakfast);
        if ("Lunch".equalsIgnoreCase(canonicalMeal)) return getString(R.string.meal_lunch);
        if ("Snacks".equalsIgnoreCase(canonicalMeal)) return getString(R.string.meal_snacks);
        if ("Dinner".equalsIgnoreCase(canonicalMeal)) return getString(R.string.meal_dinner);
        return canonicalMeal;
    }
}
