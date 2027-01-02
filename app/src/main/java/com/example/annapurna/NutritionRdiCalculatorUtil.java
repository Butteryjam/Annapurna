// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

/**
 * Computes percentage of Daily Recommended Intake (% RDI) using FDA/WHO
 * daily reference values for calories, protein, carbohydrates, and fats.
 */
public final class NutritionRdiCalculatorUtil {

    public static final double REFERENCE_CALORIES_KCAL = 2000.0;
    public static final double REFERENCE_PROTEIN_G = 50.0;
    public static final double REFERENCE_CARBS_G = 275.0;
    public static final double REFERENCE_FATS_G = 78.0;

    private NutritionRdiCalculatorUtil() {
    }

    /**
     * Returns {@code (intake / reference) * 100.0}, or {@code 0.0} when either
     * input is non-positive or non-finite. Values above 100% are preserved.
     */
    public static double calculatePercentage(double intake, double reference) {
        if (!Double.isFinite(intake) || !Double.isFinite(reference)
                || intake <= 0.0 || reference <= 0.0) {
            return 0.0;
        }
        return (intake / reference) * 100.0;
    }

    /** Returns % RDI for calories relative to the 2000 kcal daily baseline. */
    public static double calculateCaloriesPercentRdi(double caloriesKcal) {
        return calculatePercentage(caloriesKcal, REFERENCE_CALORIES_KCAL);
    }

    /** Returns % RDI for protein relative to the 50 g daily baseline. */
    public static double calculateProteinPercentRdi(double proteinGrams) {
        return calculatePercentage(proteinGrams, REFERENCE_PROTEIN_G);
    }

    /** Returns % RDI for carbohydrates relative to the 275 g daily baseline. */
    public static double calculateCarbsPercentRdi(double carbsGrams) {
        return calculatePercentage(carbsGrams, REFERENCE_CARBS_G);
    }

    /** Returns % RDI for fats relative to the 78 g daily baseline. */
    public static double calculateFatsPercentRdi(double fatsGrams) {
        return calculatePercentage(fatsGrams, REFERENCE_FATS_G);
    }
}
