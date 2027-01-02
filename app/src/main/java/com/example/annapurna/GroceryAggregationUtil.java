// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import com.example.annapurna.GroceryMergeAndAisleHelper.ParsedName;
import com.example.annapurna.GroceryMergeAndAisleHelper.Quantity;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Combines ingredient lines collected from multiple recipes. */
public final class GroceryAggregationUtil {

    private GroceryAggregationUtil() {
    }

    /**
     * Returns a new list in first-seen order. Matching ingredients with compatible
     * units share a total. Lines without a usable quantity are kept individually.
     * Null and blank lines are skipped.
     */
    public static List<String> aggregateIngredients(List<String> ingredientLines) {
        List<String> result = new ArrayList<>();
        if (ingredientLines == null) return result;

        Map<List<String>, Total> totals = new HashMap<>();
        for (String line : ingredientLines) {
            if (line == null) continue;
            String original = line.trim();
            if (original.isEmpty()) continue;
            ParsedName ingredient = GroceryMergeAndAisleHelper.parseGroceryName(original);
            if (ingredient.quantity == null || ingredient.key.isEmpty()) {
                result.add(original);
                continue;
            }

            List<String> key = Arrays.asList(ingredient.key, ingredient.quantity.family);
            Total total = totals.get(key);
            if (total == null) {
                totals.put(key, new Total(result.size(), ingredient));
            } else {
                Quantity sum = GroceryMergeAndAisleHelper.addQuantities(total.quantity, ingredient.quantity);
                if (sum != null) {
                    total.quantity = sum;
                    continue;
                }
            }
            result.add(original);
        }

        for (Total total : totals.values()) {
            if (total.quantity != total.first.quantity) {
                result.set(total.index, formatTotal(total.quantity) + " " + total.first.base);
            }
        }
        return result;
    }

    private static String formatTotal(Quantity quantity) {
        double value = quantity.displayAmount();
        String unit = quantity.displayUnit;
        String amount = RecipeScalerUtil.formatQuantity(value);
        if ("kg".equals(unit) || "l".equals(unit)) {
            // Keep whole grams or millilitres after converting to a larger unit.
            amount = BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP)
                    .stripTrailingZeros().toPlainString();
        } else if (value > 0 && "0".equals(amount)) {
            amount = BigDecimal.valueOf(value).round(MathContext.DECIMAL64)
                    .stripTrailingZeros().toPlainString();
        }
        if ("cup".equals(unit) && !"1".equals(amount)) unit = "cups";
        return unit.isEmpty() ? amount : amount + " " + unit;
    }

    private static final class Total {
        final int index;
        final ParsedName first;
        Quantity quantity;

        Total(int index, ParsedName first) {
            this.index = index;
            this.first = first;
            this.quantity = first.quantity;
        }
    }
}
