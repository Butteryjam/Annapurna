// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MealPlannerViewModel extends AndroidViewModel {

    private final MealPlanDao mealPlanDao;
    private final ExecutorService executor;
    private String cachedWeekStart;
    private LiveData<List<MealPlanEntity>> allMealPlans;
    private kotlinx.coroutines.flow.StateFlow<List<MealPlanEntity>> mealPlanStateFlow;

    public MealPlannerViewModel(@NonNull Application application) {
        super(application);
        AppDatabase database = AppDatabase.getInstance(application);
        mealPlanDao = database.mealPlanDao();
        executor = Executors.newSingleThreadExecutor();
    }

    public synchronized LiveData<List<MealPlanEntity>> getAllMealPlans() {
        String weekStart = MealPlanWeekUtil.getCurrentWeekStartDate();
        if (allMealPlans == null || !weekStart.equals(cachedWeekStart)) {
            cachedWeekStart = weekStart;
            allMealPlans = mealPlanDao.getMealPlansForWeekLive(weekStart);
            mealPlanStateFlow = null;
        }
        return allMealPlans;
    }

    /**
     * Cached bridge for the current week. The cache is rebuilt when the
     * week rolls over, so the flow never keeps serving last week.
     */
    public synchronized kotlinx.coroutines.flow.StateFlow<List<MealPlanEntity>> getMealPlanStateFlow() {
        LiveData<List<MealPlanEntity>> liveData = getAllMealPlans();
        if (mealPlanStateFlow == null) {
            mealPlanStateFlow = ViewModelCoroutinesExtensionsKt.toStateFlow(
                    liveData, this, java.util.Collections.emptyList());
        }
        return mealPlanStateFlow;
    }

    public void setMealPlan(String dayOfWeek, String mealType, int recipeId, String recipeTitle) {
        executor.execute(() -> {
            MealPlanEntity plan = new MealPlanEntity(
                    MealPlanWeekUtil.getCurrentWeekStartDate(),
                    dayOfWeek, mealType, recipeId, recipeTitle);
            mealPlanDao.insertIfRecipeExists(plan);
        });
    }

    public void removeMealPlan(String dayOfWeek, String mealType) {
        executor.execute(() -> mealPlanDao.deleteMealPlan(
                MealPlanWeekUtil.getCurrentWeekStartDate(), dayOfWeek, mealType));
    }

    public void clearEntireWeek() {
        executor.execute(() -> mealPlanDao.deleteMealPlansForWeek(
                MealPlanWeekUtil.getCurrentWeekStartDate()));
    }

    @Override
    protected void onCleared() {
        executor.shutdown();
    }
}
