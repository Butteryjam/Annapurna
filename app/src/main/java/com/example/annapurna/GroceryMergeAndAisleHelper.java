// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import org.json.JSONArray;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Smart unit merging, customizable store aisle ordering, and aisle grouped
 * WhatsApp export formatting for the grocery list.
 *
 * <p>Aisle names here are the same categories {@link GroceryGroupingHelper}
 * classifies items into, so a saved custom order drives the category sort,
 * the sticky header, and aisle grouped sharing with one vocabulary.
 */
public final class GroceryMergeAndAisleHelper {

    private static final String TAG = "AisleOrder";
    private static final String PREFS = "grocery_aisle_order";
    private static final String KEY_ORDER = "aisle_order_v1";
    private static final String AMOUNT = RecipeScalerUtil.QUANTITY_TOKEN;
    private static final String UNIT =
            "(kg|kgs|g|gm|gms|grams?|ml|l|ltr|litres?|liters?|cups?|tbsp|tablespoons?|tsp|teaspoons?|pcs?|pieces?|dozen|doz)";
    private static final Pattern UNIT_PATTERN = Pattern.compile(UNIT, Pattern.CASE_INSENSITIVE);
    private static final Pattern QTY_UNIT_PATTERN = Pattern.compile(
            "^\\s*" + AMOUNT + "\\s*([A-Za-z]+)?\\s*$");
    private static final Pattern LEADING_QTY_PATTERN = Pattern.compile(
            "^\\s*" + AMOUNT + "\\s*" + UNIT + "?\\s+(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEADING_MULTIPLIER_PATTERN = Pattern.compile(
            "^\\s*(\\d+)\\s*[xX]\\s+(.+)$");
    private static final Pattern TRAILING_QTY_PATTERN = Pattern.compile(
            "^(.+?)\\s+" + AMOUNT + "\\s*" + UNIT + "?\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TRAILING_PAREN_QTY_PATTERN = Pattern.compile(
            "^(.+?)\\s*\\(\\s*" + AMOUNT + "\\s*" + UNIT + "?\\s*\\)\\s*$",
            Pattern.CASE_INSENSITIVE);

    private static final double BASE_UNITS_PER_KILO_OR_LITER = 1000.0;
    private static final double TEASPOONS_PER_CUP = 48.0;
    private static final double TEASPOONS_PER_TABLESPOON = 3.0;
    private static final double PIECES_PER_DOZEN = 12.0;

    /** Default store walk order, matching GroceryGroupingHelper categories. */
    public static final List<String> DEFAULT_AISLE_ORDER = Arrays.asList(
            "Produce", "Dairy", "Spices", "Grains & Pulses", "General"
    );

    private GroceryMergeAndAisleHelper() {
    }

    // ------------------------------------------------------------------
    // Quantity merging
    // ------------------------------------------------------------------

    /**
     * Merges compatible quantities (e.g. "200g" + "250g" -> "450g",
     * "1 cup" + "1/2 cup" -> "1 1/2 cup", "500g" + "1kg" -> "1.5kg").
     * Incompatible or unparseable labels keep both parts ("200g + 1 cup").
     */
    public static String mergeQuantityLabels(String first, String second) {
        String a = first == null ? "" : first.trim();
        String b = second == null ? "" : second.trim();
        if (a.isEmpty()) return b;
        if (b.isEmpty()) return a;
        Quantity qa = parseQuantityLabel(a);
        Quantity qb = parseQuantityLabel(b);
        if (qa != null && qb != null) {
            String merged = mergeQuantities(qa, qb);
            if (merged != null) return merged;
        }
        return a + " + " + b;
    }

    /** One parsed amount plus unit, converted to its family base unit. */
    static final class Quantity {
        final double baseAmount;
        final String family; // g, ml, tsp, or count
        final String displayUnit;

        Quantity(double baseAmount, String family, String displayUnit) {
            this.baseAmount = baseAmount;
            this.family = family;
            this.displayUnit = displayUnit;
        }

        double displayAmount() {
            switch (displayUnit) {
                case "kg":
                case "l":
                    return baseAmount / BASE_UNITS_PER_KILO_OR_LITER;
                case "cup":
                    return baseAmount / TEASPOONS_PER_CUP;
                case "tbsp":
                    return baseAmount / TEASPOONS_PER_TABLESPOON;
                case "dozen":
                    return baseAmount / PIECES_PER_DOZEN;
                default:
                    return baseAmount;
            }
        }
    }

    static Quantity parseQuantityLabel(String label) {
        if (label == null) return null;
        Matcher m = QTY_UNIT_PATTERN.matcher(label.trim());
        if (!m.matches()) return null;
        return quantityOf(m.group(1), m.group(2));
    }

    private static Quantity quantityOf(String rawAmount, String rawUnit) {
        Double amount = RecipeScalerUtil.parseQuantity(rawAmount);
        if (amount == null) return null;
        String unit = rawUnit == null ? "" : rawUnit.toLowerCase(Locale.ROOT);
        switch (unit) {
            case "":
            case "pc":
            case "pcs":
            case "piece":
            case "pieces":
                return new Quantity(amount, "count", "");
            case "dozen":
            case "doz":
                return new Quantity(amount * PIECES_PER_DOZEN, "count", "dozen");
            case "g":
            case "gm":
            case "gms":
            case "gram":
            case "grams":
                return new Quantity(amount, "g", "g");
            case "kg":
            case "kgs":
                return new Quantity(amount * BASE_UNITS_PER_KILO_OR_LITER, "g", "kg");
            case "ml":
                return new Quantity(amount, "ml", "ml");
            case "l":
            case "ltr":
            case "litre":
            case "litres":
            case "liter":
            case "liters":
                return new Quantity(amount * BASE_UNITS_PER_KILO_OR_LITER, "ml", "l");
            case "tsp":
            case "teaspoon":
            case "teaspoons":
                return new Quantity(amount, "tsp", "tsp");
            case "tbsp":
            case "tablespoon":
            case "tablespoons":
                return new Quantity(amount * TEASPOONS_PER_TABLESPOON, "tsp", "tbsp");
            case "cup":
            case "cups":
                return new Quantity(amount * TEASPOONS_PER_CUP, "tsp", "cup");
            default:
                // Unknown unit: only merges with the identical unit.
                return new Quantity(amount, "unit:" + unit, unit);
        }
    }

    /** Merged label, or null when the two quantities cannot be combined. */
    static String mergeQuantities(Quantity a, Quantity b) {
        Quantity merged = addQuantities(a, b);
        if (merged == null) return null;
        double amount = merged.displayAmount();
        boolean kitchenFraction = "tsp".equals(merged.family) || "dozen".equals(merged.displayUnit);
        String number = kitchenFraction && amount < Integer.MAX_VALUE - 1
                ? KitchenFeatureHelpers.formatKitchenFraction(amount) : formatCleanNumber(amount);
        if (merged.displayUnit.isEmpty()) return number;
        String separator = "g".equals(merged.family) || "ml".equals(merged.family) ? "" : " ";
        return number + separator + merged.displayUnit;
    }

    /** Adds compatible quantities before any display rounding takes place. */
    static Quantity addQuantities(Quantity a, Quantity b) {
        if (a == null || b == null || !a.family.equals(b.family)) return null;
        double sum = a.baseAmount + b.baseAmount;
        if (!Double.isFinite(sum)) return null;
        String unit;
        switch (a.family) {
            case "g":
                unit = sum >= BASE_UNITS_PER_KILO_OR_LITER ? "kg" : "g";
                break;
            case "ml":
                unit = sum >= BASE_UNITS_PER_KILO_OR_LITER ? "l" : "ml";
                break;
            case "tsp":
                unit = largerSpoonUnit(a.displayUnit, b.displayUnit);
                break;
            case "count":
                unit = a.displayUnit.equals(b.displayUnit) ? a.displayUnit : "";
                break;
            default:
                unit = a.displayUnit;
        }
        return new Quantity(sum, a.family, unit);
    }

    private static String largerSpoonUnit(String a, String b) {
        if ("cup".equals(a) || "cup".equals(b)) return "cup";
        if ("tbsp".equals(a) || "tbsp".equals(b)) return "tbsp";
        return "tsp";
    }

    private static String formatCleanNumber(double value) {
        if (value >= 1.0e15) return RecipeScalerUtil.formatQuantity(value);
        if (Math.abs(value - Math.rint(value)) < 0.001) {
            return String.valueOf(Math.round(value));
        }
        String s = String.format(Locale.ROOT, "%.2f", value);
        while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }

    // ------------------------------------------------------------------
    // Whole item merging (item 31)
    // ------------------------------------------------------------------

    /** A grocery name split into its base item and optional quantity. */
    static final class ParsedName {
        final String base;
        final Quantity quantity; // null when the name carries no quantity
        final String key;

        ParsedName(String base, Quantity quantity) {
            this.base = base;
            this.quantity = quantity;
            this.key = normalizeItemKey(base);
        }
    }

    /**
     * Splits names like "200g Paneer", "Paneer 200g", "2 Onions",
     * "Eggs 12", or "Milk (500ml)" into base plus quantity. A name with no
     * recognizable quantity keeps the whole text as its base.
     */
    static ParsedName parseGroceryName(String name) {
        String trimmed = name == null ? "" : name.trim();
        Matcher multiplier = LEADING_MULTIPLIER_PATTERN.matcher(trimmed);
        if (multiplier.matches()) {
            return parsedQuantityName(trimmed, multiplier.group(2), multiplier.group(1), "");
        }
        Matcher leading = LEADING_QTY_PATTERN.matcher(trimmed);
        if (leading.matches() && hasLetter(leading.group(3))) {
            if (RecipeScalerUtil.isQuantityRange(trimmed.substring(leading.end(1)))
                    || leading.group(3).startsWith("/")
                    || (leading.group(2) == null && UNIT_PATTERN.matcher(leading.group(3)).matches())) {
                return new ParsedName(trimmed, null);
            }
            return parsedQuantityName(trimmed, leading.group(3), leading.group(1), leading.group(2));
        }
        Matcher paren = TRAILING_PAREN_QTY_PATTERN.matcher(trimmed);
        if (paren.matches() && hasLetter(paren.group(1))) {
            return parsedQuantityName(trimmed, paren.group(1), paren.group(2), paren.group(3));
        }
        Matcher trailing = TRAILING_QTY_PATTERN.matcher(trimmed);
        if (trailing.matches() && hasLetter(trailing.group(1))
                && !RecipeScalerUtil.endsWithQuantityRangeStart(trailing.group(1))
                && (trailing.group(3) != null || isPlainCountBase(trailing.group(1)))) {
            return parsedQuantityName(trimmed, trailing.group(1), trailing.group(2), trailing.group(3));
        }
        return new ParsedName(trimmed, null);
    }

    private static ParsedName parsedQuantityName(String original, String base, String amount, String unit) {
        Quantity quantity = quantityOf(amount, unit);
        return quantity == null || !Double.isFinite(quantity.baseAmount)
                ? new ParsedName(original, null)
                : new ParsedName(base.trim(), quantity);
    }

    private static boolean hasLetter(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) return true;
        }
        return false;
    }

    // A trailing bare number only reads as a count for short plain item
    // names ("Eggs 12", "Onions 2"), not longer descriptive labels.
    private static boolean isPlainCountBase(String base) {
        String b = base.trim();
        return !b.isEmpty() && b.split("\\s+").length <= 3 && !b.contains(",");
    }

    /**
     * Match key for deduplication: case, spacing, punctuation, a trailing
     * descriptor after a comma, and simple plurals are ignored, so
     * "2 Onions", "onion", and "Onion, chopped" all match.
     */
    static String normalizeItemKey(String base) {
        if (base == null) return "";
        String s = Normalizer.normalize(base.toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
        int comma = s.indexOf(',');
        if (comma >= 0) s = s.substring(0, comma);
        s = s.replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").trim();
        if (s.isEmpty()) return s;
        String[] words = s.split(" ");
        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(singularize(word));
        }
        return sb.toString();
    }

    private static String singularize(String word) {
        if (word.length() <= 3) return word;
        if (word.endsWith("ies")) return word.substring(0, word.length() - 3) + "y";
        if (word.endsWith("oes")) return word.substring(0, word.length() - 2);
        if (word.endsWith("ses") || word.endsWith("xes") || word.endsWith("zes")
                || word.endsWith("ches") || word.endsWith("shes")) {
            return word.substring(0, word.length() - 2);
        }
        if (word.endsWith("s") && !word.endsWith("ss") && !word.endsWith("us")
                && !word.endsWith("is")) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }

    /** Outcome of planning a merged grocery insert. */
    public static final class MergePlan {
        public final List<GroceryItemEntity> toInsert = new ArrayList<>();
        public final List<GroceryItemEntity> toUpdate = new ArrayList<>();
        public int addedCount;
        public int mergedCount;
        public int duplicateCount;
    }

    private static final class WorkingItem {
        GroceryItemEntity entity;
        ParsedName parsed;
        boolean isExisting;

        WorkingItem(GroceryItemEntity entity, ParsedName parsed, boolean isExisting) {
            this.entity = entity;
            this.parsed = parsed;
            this.isExisting = isExisting;
        }
    }

    /**
     * Plans adding {@code incoming} to the unpurchased rows of
     * {@code existing}. Same item with compatible quantities merges into one
     * row with summed quantity; a plain repeat counts as a duplicate; an
     * item already bought does not block a fresh row. Duplicates inside the
     * incoming batch merge with each other too. Existing rows are never
     * mutated: updates are detached copies in {@link MergePlan#toUpdate}.
     */
    public static MergePlan planMerge(
            List<GroceryItemEntity> existing, List<GroceryItemEntity> incoming) {
        MergePlan plan = new MergePlan();
        Map<String, List<WorkingItem>> byKey = new HashMap<>();
        if (existing != null) {
            for (GroceryItemEntity item : existing) {
                if (item == null || item.isPurchased()
                        || item.getName() == null || item.getName().trim().isEmpty()) {
                    continue;
                }
                ParsedName parsed = parseGroceryName(item.getName());
                if (parsed.key.isEmpty()) continue;
                byKey.computeIfAbsent(parsed.key, k -> new ArrayList<>())
                        .add(new WorkingItem(item, parsed, true));
            }
        }
        Set<Integer> updateIds = new HashSet<>();
        if (incoming == null) return plan;
        for (GroceryItemEntity candidate : incoming) {
            if (candidate == null || candidate.getName() == null
                    || candidate.getName().trim().isEmpty()) {
                continue;
            }
            ParsedName parsed = parseGroceryName(candidate.getName());
            List<WorkingItem> matches = parsed.key.isEmpty()
                    ? null : byKey.get(parsed.key);
            WorkingItem target = null;
            String mergedName = null;
            boolean plainDuplicate = false;
            if (matches != null) {
                for (WorkingItem match : matches) {
                    String name = mergedDisplayName(match.parsed, parsed);
                    if (name != null) {
                        target = match;
                        mergedName = name;
                        break;
                    }
                    if (match.parsed.quantity == null || parsed.quantity == null) {
                        plainDuplicate = true;
                    }
                }
            }
            if (target != null) {
                if (mergedName.equals(target.entity.getName().trim())) {
                    plan.duplicateCount++;
                } else {
                    applyMergedName(plan, target, mergedName, updateIds);
                    plan.mergedCount++;
                }
            } else if (plainDuplicate) {
                plan.duplicateCount++;
            } else {
                plan.toInsert.add(candidate);
                plan.addedCount++;
                if (!parsed.key.isEmpty()) {
                    byKey.computeIfAbsent(parsed.key, k -> new ArrayList<>())
                            .add(new WorkingItem(candidate, parsed, false));
                }
            }
        }
        return plan;
    }

    private static void applyMergedName(
            MergePlan plan, WorkingItem target, String mergedName, Set<Integer> updateIds) {
        if (target.isExisting) {
            GroceryItemEntity copy = GroceryGroupingHelper.copyItem(target.entity);
            copy.setName(mergedName);
            if (updateIds.add(copy.getId())) {
                plan.toUpdate.add(copy);
            } else {
                for (GroceryItemEntity pending : plan.toUpdate) {
                    if (pending.getId() == copy.getId()) pending.setName(mergedName);
                }
            }
            target.entity = copy;
            target.isExisting = false;
        } else {
            target.entity.setName(mergedName);
        }
        target.parsed = parseGroceryName(mergedName);
    }

    /**
     * Display name after merging {@code incoming} into {@code existing}, or
     * null when quantities are incompatible and both rows should stay.
     * The existing base wording wins so the row the user already sees keeps
     * its name, only its quantity grows.
     */
    private static String mergedDisplayName(ParsedName existing, ParsedName incoming) {
        if (existing.quantity == null && incoming.quantity == null) {
            return existing.base;
        }
        if (existing.quantity == null) {
            return quantityLabel(incoming.quantity) + " " + existing.base;
        }
        if (incoming.quantity == null) {
            return quantityLabel(existing.quantity) + " " + existing.base;
        }
        String merged = mergeQuantities(existing.quantity, incoming.quantity);
        return merged == null ? null : merged + " " + existing.base;
    }

    private static String quantityLabel(Quantity quantity) {
        String merged = mergeQuantities(
                new Quantity(0.0, quantity.family, quantity.displayUnit), quantity);
        return merged != null ? merged : formatCleanNumber(quantity.baseAmount);
    }

    // ------------------------------------------------------------------
    // Aisle order (item 35)
    // ------------------------------------------------------------------

    public static void saveAisleOrder(Context context, List<String> order) {
        if (context == null || order == null || order.isEmpty()) return;
        JSONArray arr = new JSONArray();
        for (String aisle : normalizeAisleOrder(order)) arr.put(aisle);
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_ORDER, arr.toString()).apply();
    }

    public static List<String> loadAisleOrder(Context context) {
        if (context == null) return new ArrayList<>(DEFAULT_AISLE_ORDER);
        String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_ORDER, "");
        if (raw == null || raw.isEmpty()) return new ArrayList<>(DEFAULT_AISLE_ORDER);
        List<String> stored = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i, "").trim();
                if (!v.isEmpty()) stored.add(v);
            }
        } catch (Exception e) {
            AppLog.warn(TAG, "Corrupt aisle order JSON", e);
        }
        return normalizeAisleOrder(stored);
    }

    /**
     * Maps any stored order onto the five known categories, translating the
     * older Grains/Frozen/Other names, dropping duplicates and unknowns,
     * and appending any missing category in default order.
     */
    public static List<String> normalizeAisleOrder(List<String> order) {
        List<String> out = new ArrayList<>();
        if (order != null) {
            for (String aisle : order) {
                String mapped = mapLegacyAisle(aisle);
                if (mapped != null && !out.contains(mapped)) out.add(mapped);
            }
        }
        for (String def : DEFAULT_AISLE_ORDER) {
            if (!out.contains(def)) out.add(def);
        }
        return out;
    }

    private static String mapLegacyAisle(String aisle) {
        if (aisle == null) return null;
        switch (aisle.trim()) {
            case "Produce":
            case "Dairy":
            case "Spices":
            case "Grains & Pulses":
            case "General":
                return aisle.trim();
            case "Grains":
                return "Grains & Pulses";
            case "Frozen":
            case "Other":
                return "General";
            default:
                return null;
        }
    }

    /** Moves one aisle up or down, returning the new order. */
    public static List<String> moveAisle(List<String> order, int index, int delta) {
        List<String> out = normalizeAisleOrder(order);
        int target = index + delta;
        if (index < 0 || index >= out.size() || target < 0 || target >= out.size()) {
            return out;
        }
        String moved = out.remove(index);
        out.add(target, moved);
        return out;
    }

    public static String guessAisle(String itemName) {
        return GroceryGroupingHelper.classifyAisleCategory(itemName);
    }

    /** Formats grocery items grouped neatly by aisle for WhatsApp / text sharing. */
    public static String formatGroceryListByAisle(
            List<GroceryItemEntity> items, List<String> aisleOrder, boolean includeCheckboxes) {
        if (items == null || items.isEmpty()) return "";
        List<String> order = normalizeAisleOrder(aisleOrder);
        Map<String, List<GroceryItemEntity>> grouped = new LinkedHashMap<>();
        for (String aisle : order) grouped.put(aisle, new ArrayList<>());
        for (GroceryItemEntity item : items) {
            if (item == null || item.getName() == null || item.getName().trim().isEmpty()) continue;
            String aisle = guessAisle(item.getName());
            grouped.computeIfAbsent(aisle, k -> new ArrayList<>()).add(item);
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<GroceryItemEntity>> entry : grouped.entrySet()) {
            if (entry.getValue().isEmpty()) continue;
            if (sb.length() > 0) sb.append("\n");
            sb.append(entry.getKey()).append(":\n");
            for (GroceryItemEntity item : entry.getValue()) {
                String prefix = includeCheckboxes ? (item.isPurchased() ? "[x] " : "[ ] ") : "* ";
                sb.append(prefix).append(item.getName().trim()).append('\n');
            }
        }
        return sb.toString().trim();
    }
}
