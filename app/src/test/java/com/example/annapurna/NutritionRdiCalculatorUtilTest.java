// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class NutritionRdiCalculatorUtilTest {

    private static final double DELTA = 1e-6;

    @Test
    public void calculatePercentage_ordinaryAndBaselineValues() {
        assertEquals(25.0, NutritionRdiCalculatorUtil.calculateCaloriesPercentRdi(500.0), DELTA);
        assertEquals(50.0, NutritionRdiCalculatorUtil.calculateProteinPercentRdi(25.0), DELTA);
        assertEquals(50.0, NutritionRdiCalculatorUtil.calculateCarbsPercentRdi(137.5), DELTA);
        assertEquals(50.0, NutritionRdiCalculatorUtil.calculateFatsPercentRdi(39.0), DELTA);

        assertEquals(100.0,
                NutritionRdiCalculatorUtil.calculateCaloriesPercentRdi(
                        NutritionRdiCalculatorUtil.REFERENCE_CALORIES_KCAL),
                DELTA);
        assertEquals(100.0,
                NutritionRdiCalculatorUtil.calculateProteinPercentRdi(
                        NutritionRdiCalculatorUtil.REFERENCE_PROTEIN_G),
                DELTA);
        assertEquals(100.0,
                NutritionRdiCalculatorUtil.calculateCarbsPercentRdi(
                        NutritionRdiCalculatorUtil.REFERENCE_CARBS_G),
                DELTA);
        assertEquals(100.0,
                NutritionRdiCalculatorUtil.calculateFatsPercentRdi(
                        NutritionRdiCalculatorUtil.REFERENCE_FATS_G),
                DELTA);
    }

    @Test
    public void calculatePercentage_zeroIntakeReturnsZero() {
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculateCaloriesPercentRdi(0.0), DELTA);
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculateProteinPercentRdi(0.0), DELTA);
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculateCarbsPercentRdi(0.0), DELTA);
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculateFatsPercentRdi(0.0), DELTA);
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculatePercentage(0.0, 100.0), DELTA);
    }

    @Test
    public void calculatePercentage_fractionalValuesPreservePrecision() {
        assertEquals(12.525, NutritionRdiCalculatorUtil.calculateCaloriesPercentRdi(250.5), DELTA);
        assertEquals(2.5, NutritionRdiCalculatorUtil.calculateProteinPercentRdi(1.25), DELTA);
        assertEquals(3.6363636, NutritionRdiCalculatorUtil.calculateCarbsPercentRdi(10.0), DELTA);
        assertEquals(5.0, NutritionRdiCalculatorUtil.calculateFatsPercentRdi(3.9), DELTA);
    }

    @Test
    public void calculatePercentage_valuesAboveHundredAreNotCapped() {
        assertEquals(125.0, NutritionRdiCalculatorUtil.calculateCaloriesPercentRdi(2500.0), DELTA);
        assertEquals(150.0, NutritionRdiCalculatorUtil.calculateProteinPercentRdi(75.0), DELTA);
        assertEquals(120.0, NutritionRdiCalculatorUtil.calculateCarbsPercentRdi(330.0), DELTA);
        assertEquals(150.0, NutritionRdiCalculatorUtil.calculateFatsPercentRdi(117.0), DELTA);
    }

    @Test
    public void calculatePercentage_negativeAndNonFiniteIntakeReturnZero() {
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculateCaloriesPercentRdi(-10.0), DELTA);
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculateProteinPercentRdi(-10.0), DELTA);
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculateCarbsPercentRdi(-10.0), DELTA);
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculateFatsPercentRdi(-10.0), DELTA);

        assertEquals(0.0, NutritionRdiCalculatorUtil.calculateCaloriesPercentRdi(Double.NaN), DELTA);
        assertEquals(0.0,
                NutritionRdiCalculatorUtil.calculateCaloriesPercentRdi(Double.POSITIVE_INFINITY),
                DELTA);
        assertEquals(0.0,
                NutritionRdiCalculatorUtil.calculateCaloriesPercentRdi(Double.NEGATIVE_INFINITY),
                DELTA);
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculatePercentage(Double.NaN, 100.0), DELTA);
        assertEquals(0.0,
                NutritionRdiCalculatorUtil.calculatePercentage(Double.POSITIVE_INFINITY, 100.0),
                DELTA);
        assertEquals(0.0,
                NutritionRdiCalculatorUtil.calculatePercentage(Double.NEGATIVE_INFINITY, 100.0),
                DELTA);
    }

    @Test
    public void calculatePercentage_handlesCustomAndInvalidReferences() {
        assertEquals(25.0, NutritionRdiCalculatorUtil.calculatePercentage(30.0, 120.0), DELTA);
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculatePercentage(50.0, 0.0), DELTA);
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculatePercentage(50.0, -50.0), DELTA);
        assertEquals(0.0, NutritionRdiCalculatorUtil.calculatePercentage(50.0, Double.NaN), DELTA);
        assertEquals(0.0,
                NutritionRdiCalculatorUtil.calculatePercentage(50.0, Double.POSITIVE_INFINITY),
                DELTA);
    }
}
