// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.text.TextUtils;

import androidx.core.app.TaskStackBuilder;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TodayMealWidgetProvider extends AppWidgetProvider {

    public static void sendRefreshBroadcast(Context context) {
        Context appContext = LanguageHelper.localizedContext(context.getApplicationContext());
        AppWidgetManager manager = AppWidgetManager.getInstance(appContext);
        ComponentName componentName = new ComponentName(appContext, TodayMealWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(componentName);
        if (ids != null && ids.length > 0) {
            Intent updateIntent = new Intent(appContext, TodayMealWidgetProvider.class);
            updateIntent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
            updateIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
            appContext.sendBroadcast(updateIntent);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        final PendingResult pendingResult = goAsync();
        Context rawAppContext = context.getApplicationContext();
        Context appContext = LanguageHelper.localizedContext(rawAppContext);

        Runnable work = () -> {
            try {
                Date now = new Date();
                String queryDay = new SimpleDateFormat("EEEE", Locale.US).format(now);
                String displayDay = new SimpleDateFormat("EEEE", LanguageHelper.effectiveLocale(appContext)).format(now);

                AppDatabase db = AppDatabase.getInstance(rawAppContext);
                List<MealPlanEntity> plans = db.mealPlanDao().getMealPlansForDay(
                        MealPlanWeekUtil.getCurrentWeekStartDate(), queryDay);

                List<List<MealPlanEntity>> slots = groupMeals(plans);

                Intent plannerIntent = new Intent(appContext, MealPlannerActivity.class);
                PendingIntent plannerPendingIntent = TaskStackBuilder.create(appContext)
                        .addNextIntentWithParentStack(plannerIntent)
                        .getPendingIntent(0, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

                String selectedTheme = ThemeHelper.getSavedKitchenTheme(appContext);
                int widgetBgRes = R.drawable.bg_widget_kesar;
                if (ThemeHelper.THEME_TULSI.equals(selectedTheme)) widgetBgRes = R.drawable.bg_widget_tulsi;
                else if (ThemeHelper.THEME_MITTI.equals(selectedTheme)) widgetBgRes = R.drawable.bg_widget_mitti;
                else if (ThemeHelper.THEME_MASALA.equals(selectedTheme)) widgetBgRes = R.drawable.bg_widget_masala;
                else if (ThemeHelper.THEME_HALDI.equals(selectedTheme)) widgetBgRes = R.drawable.bg_widget_haldi;

                for (int appWidgetId : appWidgetIds) {
                    RemoteViews views = new RemoteViews(appContext.getPackageName(), R.layout.widget_today_meals);
                    views.setInt(R.id.widgetContainer, "setBackgroundResource", widgetBgRes);
                    views.setTextViewText(R.id.tvWidgetTitle, appContext.getString(R.string.widget_title_format, displayDay));
                    views.setOnClickPendingIntent(R.id.widgetContainer, plannerPendingIntent);

                    int[] rowIds = {R.id.tvWidgetBreakfast, R.id.tvWidgetLunch,
                            R.id.tvWidgetSnacks, R.id.tvWidgetDinner};
                    int[] formats = {R.string.widget_breakfast_format, R.string.widget_lunch_format,
                            R.string.widget_snacks_format, R.string.widget_dinner_format};
                    for (int i = 0; i < slots.size(); i++) {
                        List<MealPlanEntity> meals = slots.get(i);
                        views.setTextViewText(rowIds[i], appContext.getString(formats[i],
                                mealNames(appContext, meals)));
                        views.setOnClickPendingIntent(rowIds[i], createSlotPendingIntent(
                                appContext, appWidgetId, i + 1, meals, plannerPendingIntent));
                    }

                    appWidgetManager.updateAppWidget(appWidgetId, views);
                }
            } finally {
                if (pendingResult != null) pendingResult.finish();
            }
        };

        if (rawAppContext instanceof AnnapurnaApp) {
            ((AnnapurnaApp) rawAppContext).getDiskIOExecutor().execute(work);
        } else {
            new Thread(work).start();
        }
    }

    // Use the persisted row IDs for deterministic ordering within each slot.
    // Do not change the DAO ordering for the planner and sharing flows.
    static List<List<MealPlanEntity>> groupMeals(List<MealPlanEntity> plans) {
        List<List<MealPlanEntity>> slots = Arrays.asList(
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        String[] mealTypes = {"Breakfast", "Lunch", "Snacks", "Dinner"};
        for (MealPlanEntity plan : plans) {
            for (int i = 0; i < mealTypes.length; i++) {
                if (mealTypes[i].equalsIgnoreCase(plan.getMealType())) {
                    slots.get(i).add(plan);
                    break;
                }
            }
        }
        for (List<MealPlanEntity> slot : slots) {
            slot.sort(Comparator.comparingInt(MealPlanEntity::getId));
        }
        return slots;
    }

    static String mealNames(Context context, List<MealPlanEntity> meals) {
        List<String> names = new ArrayList<>();
        for (MealPlanEntity meal : meals) {
            if (!TextUtils.isEmpty(meal.getRecipeName())) {
                names.add(meal.getRecipeName());
            }
        }
        return names.isEmpty() ? context.getString(R.string.widget_none) : TextUtils.join(", ", names);
    }

    static PendingIntent createSlotPendingIntent(
            Context context,
            int appWidgetId,
            int slotIndex,
            List<MealPlanEntity> meals,
            PendingIntent fallbackPlannerIntent
    ) {
        if (meals.isEmpty()) {
            return fallbackPlannerIntent;
        }
        Intent target;
        if (meals.size() > 1) {
            // Open a chooser for this slot instead of a planner card that only
            // supports one canonical meal-type key.
            target = new Intent(context, MealPlannerActivity.class);
            target.putExtra(MealPlannerActivity.EXTRA_WIDGET_SLOT, slotIndex);
        } else {
            int recipeId = meals.get(0).getRecipeId();
            if (recipeId <= 0) return fallbackPlannerIntent;
            target = new Intent(context, RecipeDetailActivity.class);
            target.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, recipeId);
        }
        int requestCode = (appWidgetId * 10) + slotIndex;
        PendingIntent detailPendingIntent = TaskStackBuilder.create(context)
                .addNextIntentWithParentStack(target)
                .getPendingIntent(requestCode, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return detailPendingIntent != null ? detailPendingIntent : fallbackPlannerIntent;
    }
}
