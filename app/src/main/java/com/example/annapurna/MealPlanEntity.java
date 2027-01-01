// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "meal_plans",
        indices = {@Index(value = {"weekStartDate", "dayOfWeek", "mealType"}, unique = true),
                @Index("dayOfWeek"), @Index("recipeId")},
        foreignKeys = @ForeignKey(entity = RecipeEntity.class,
                parentColumns = "id", childColumns = "recipeId",
                onDelete = ForeignKey.CASCADE))
public class MealPlanEntity {

    @PrimaryKey(autoGenerate = true)
    private int id;

    @ColumnInfo(defaultValue = "'1970-01-05'")
    private String weekStartDate = MealPlanWeekUtil.getCurrentWeekStartDate();
    private String dayOfWeek; // "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    private String mealType;  // "Breakfast", "Lunch", "Snacks", "Dinner"
    private int recipeId;
    private String recipeName;

    public MealPlanEntity() {
    }

    @Ignore
    public MealPlanEntity(String dayOfWeek, String mealType, int recipeId, String recipeName) {
        this(MealPlanWeekUtil.getCurrentWeekStartDate(), dayOfWeek, mealType, recipeId, recipeName);
    }

    @Ignore
    public MealPlanEntity(String weekStartDate, String dayOfWeek, String mealType, int recipeId, String recipeName) {
        this.weekStartDate = weekStartDate;
        this.dayOfWeek = dayOfWeek;
        this.mealType = mealType;
        this.recipeId = recipeId;
        this.recipeName = recipeName;
    }

    public String getWeekStartDate() {
        return weekStartDate;
    }

    public void setWeekStartDate(String weekStartDate) {
        this.weekStartDate = weekStartDate;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getDayOfWeek() {
        return dayOfWeek;
    }

    public void setDayOfWeek(String dayOfWeek) {
        this.dayOfWeek = dayOfWeek;
    }

    public String getMealType() {
        return mealType;
    }

    public void setMealType(String mealType) {
        this.mealType = mealType;
    }

    public int getRecipeId() {
        return recipeId;
    }

    public void setRecipeId(int recipeId) {
        this.recipeId = recipeId;
    }

    public String getRecipeName() {
        return recipeName;
    }

    public void setRecipeName(String recipeName) {
        this.recipeName = recipeName;
    }
}
