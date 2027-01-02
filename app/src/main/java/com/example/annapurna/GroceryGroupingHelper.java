// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure grocery list logic lifted out of GroceryListActivity: sorting,
 * purchased snapshots for undo, duplicate checks, and pantry matching.
 */
public final class GroceryGroupingHelper {

    public static final int SORT_DEFAULT = 0;
    public static final int SORT_AZ = 1;
    public static final int SORT_CATEGORY = 2;

    /** Stored quantity text for pantry items added without a quantity. */
    public static final String PANTRY_IN_STOCK = "In Stock";

    private GroceryGroupingHelper() {
    }

    /**
     * Default keeps stored order. A-Z and category put unpurchased items first,
     * then sort by trimmed name within each group, newest first on ties.
     */
    public static List<GroceryItemEntity> sortGroceryItems(
            List<GroceryItemEntity> items, int sortMode) {
        return sortGroceryItems(items, sortMode, null);
    }

    /**
     * As {@link #sortGroceryItems(List, int)}, with category sorting
     * following the user's saved aisle order when one is supplied.
     */
    public static List<GroceryItemEntity> sortGroceryItems(
            List<GroceryItemEntity> items, int sortMode, List<String> aisleOrder) {
        List<GroceryItemEntity> sorted = items != null ? new ArrayList<>(items) : new ArrayList<>();
        if (sortMode == SORT_AZ || sortMode == SORT_CATEGORY) {
            sorted.sort((a, b) -> {
                if (a == null && b == null) return 0;
                if (a == null) return 1;
                if (b == null) return -1;
                int purchasedCmp = Boolean.compare(a.isPurchased(), b.isPurchased());
                if (purchasedCmp != 0) {
                    return purchasedCmp;
                }
                if (sortMode == SORT_CATEGORY) {
                    int aisleA = aislePriority(classifyAisleCategory(a.getName()), aisleOrder);
                    int aisleB = aislePriority(classifyAisleCategory(b.getName()), aisleOrder);
                    if (aisleA != aisleB) return Integer.compare(aisleA, aisleB);
                }
                String nameA = a.getName() != null ? a.getName().trim() : "";
                String nameB = b.getName() != null ? b.getName().trim() : "";
                int nameCmp = nameA.compareToIgnoreCase(nameB);
                return nameCmp != 0 ? nameCmp : Integer.compare(b.getId(), a.getId());
            });
        }
        return sorted;
    }

    /** Items in the given aisle category; a null category keeps the whole list. */
    public static List<GroceryItemEntity> filterByCategory(
            List<GroceryItemEntity> items, String category) {
        List<GroceryItemEntity> filtered = new ArrayList<>();
        if (items != null) {
            for (GroceryItemEntity item : items) {
                if (item != null && (category == null
                        || category.equals(classifyAisleCategory(item.getName())))) {
                    filtered.add(item);
                }
            }
        }
        return filtered;
    }

    // Include the heading in the diff so deleting or moving the first item
    // rebinds its successor even if that item's contents have not changed.
    static final class Row {
        final GroceryItemEntity item;
        final String heading;

        Row(GroceryItemEntity item, String heading) {
            this.item = item;
            this.heading = heading;
        }
    }

    static List<Row> displayRows(List<GroceryItemEntity> items, int mode) {
        return displayRows(items, mode, null);
    }

    static List<Row> displayRows(List<GroceryItemEntity> items, int mode, List<String> aisleOrder) {
        List<Row> rows = new ArrayList<>();
        String previous = null;
        boolean purchased = false;
        for (GroceryItemEntity item : sortGroceryItems(items, mode, aisleOrder)) {
            if (item == null) continue;
            String category = mode == SORT_CATEGORY ? classifyAisleCategory(item.getName()) : null;
            boolean first = !Objects.equals(category, previous) || item.isPurchased() != purchased;
            rows.add(new Row(item, first ? category : null));
            previous = category;
            purchased = item.isPurchased();
        }
        return rows;
    }

    public static GroceryItemEntity copyItem(GroceryItemEntity item) {
        GroceryItemEntity copy = new GroceryItemEntity();
        copy.setId(item.getId());
        copy.setName(item.getName());
        copy.setSource(item.getSource());
        copy.setPurchased(item.isPurchased());
        copy.setTimestamp(item.getTimestamp());
        return copy;
    }

    /** Detached copy of a pantry item (id, name, quantity, availability, expiry), so removing it can be undone. */
    public static PantryItemEntity copyPantryItem(PantryItemEntity item) {
        if (item == null) {
            return null;
        }
        PantryItemEntity copy = new PantryItemEntity();
        copy.setId(item.getId());
        copy.setName(item.getName());
        copy.setQuantity(item.getQuantity());
        copy.setAvailable(item.isAvailable());
        copy.setExpiryDateMillis(item.getExpiryDateMillis());
        return copy;
    }

    /** Detached copies of the purchased items, so clearing them can be undone. */
    public static List<GroceryItemEntity> snapshotPurchasedItems(List<GroceryItemEntity> items) {
        List<GroceryItemEntity> snapshot = new ArrayList<>();
        if (items != null) {
            for (GroceryItemEntity item : items) {
                if (item != null && item.isPurchased()) {
                    snapshot.add(copyItem(item));
                }
            }
        }
        return snapshot;
    }

    public static int countPurchased(List<GroceryItemEntity> items) {
        int purchased = 0;
        if (items != null) {
            for (GroceryItemEntity item : items) {
                if (item != null && item.isPurchased()) {
                    purchased++;
                }
            }
        }
        return purchased;
    }

    /** Names still to buy, in the given (already sorted) order, blanks dropped. */
    public static List<String> unpurchasedNames(List<GroceryItemEntity> sortedItems) {
        List<String> names = new ArrayList<>();
        if (sortedItems != null) {
            for (GroceryItemEntity item : sortedItems) {
                if (item != null && !item.isPurchased()
                        && item.getName() != null && !item.getName().trim().isEmpty()) {
                    names.add(item.getName());
                }
            }
        }
        return names;
    }

    /** True when an unpurchased item already carries this name (case-insensitive). */
    public static boolean hasUnpurchasedDuplicate(List<GroceryItemEntity> items, String name) {
        if (items != null && name != null) {
            for (GroceryItemEntity item : items) {
                if (item != null && !item.isPurchased() && item.getName() != null
                        && item.getName().trim().equalsIgnoreCase(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True when a pantry item already carries this name (case-insensitive). */
    public static boolean hasPantryDuplicate(List<PantryItemEntity> items, String name) {
        if (items != null && name != null) {
            for (PantryItemEntity item : items) {
                if (item != null && item.getName() != null
                        && item.getName().trim().equalsIgnoreCase(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * New pantry rows for the purchased items, in list order. Blank names and
     * names the pantry already has are skipped, as are repeats in the list.
     */
    public static List<PantryItemEntity> newPantryItemsFor(
            List<GroceryItemEntity> purchasedItems, List<PantryItemEntity> pantryItems) {
        List<PantryItemEntity> added = new ArrayList<>();
        if (purchasedItems != null) {
            for (GroceryItemEntity item : purchasedItems) {
                String name = item != null && item.getName() != null ? item.getName().trim() : "";
                if (!name.isEmpty() && !hasPantryDuplicate(pantryItems, name)
                        && !hasPantryDuplicate(added, name)) {
                    added.add(new PantryItemEntity(name, PANTRY_IN_STOCK));
                }
            }
        }
        return added;
    }

    /**
     * Ids of unpurchased grocery items found in the pantry, in list order,
     * for the caller to mark purchased.
     */
    public static List<Integer> pantryMatchIds(
            List<GroceryItemEntity> groceryItems, List<PantryItemEntity> pantryItems) {
        List<Integer> matchedIds = new ArrayList<>();
        if (groceryItems == null || pantryItems == null) {
            return matchedIds;
        }
        for (GroceryItemEntity grocery : groceryItems) {
            if (grocery == null || grocery.isPurchased() || grocery.getName() == null) {
                continue;
            }
            for (PantryItemEntity pantry : pantryItems) {
                if (pantry != null
                        && RecipeScalerUtil.matchesPantryItem(grocery.getName(), pantry.getName())) {
                    matchedIds.add(grocery.getId());
                    break;
                }
            }
        }
        return matchedIds;
    }

    /** Row-content equality for list diffing (timestamp deliberately excluded). */
    public static boolean sameItemContents(GroceryItemEntity oldItem, GroceryItemEntity newItem) {
        return oldItem.getId() == newItem.getId()
                && Objects.equals(oldItem.getName(), newItem.getName())
                && Objects.equals(oldItem.getSource(), newItem.getSource())
                && oldItem.isPurchased() == newItem.isPurchased();
    }

    /**
     * Classifies a grocery item into a supermarket aisle category.
     */
    public static String classifyAisleCategory(String itemName) {
        if (itemName == null || itemName.trim().isEmpty()) return "General";
        String lower = itemName.toLowerCase(java.util.Locale.ROOT);

        if (lower.contains("milk") || lower.contains("paneer") || lower.contains("curd") || lower.contains("ghee") || lower.contains("butter") || lower.contains("cheese")) {
            return "Dairy";
        }
        if (lower.contains("onion") || lower.contains("tomato") || lower.contains("potato") || lower.contains("chili") || lower.contains("coriander") || lower.contains("garlic") || lower.contains("ginger")) {
            return "Produce";
        }
        if (lower.contains("turmeric") || lower.contains("salt") || lower.contains("hing") || lower.contains("cumin") || lower.contains("masala") || lower.contains("pepper") || lower.contains("cardamom")) {
            return "Spices";
        }
        if (lower.contains("rice") || lower.contains("dal") || lower.contains("flour") || lower.contains("atta") || lower.contains("poha") || lower.contains("sooji")) {
            return "Grains & Pulses";
        }
        return "General";
    }

    /**
     * Sorts grocery items according to standard supermarket aisle route order.
     */
    public static List<GroceryItemEntity> sortItemsByAisleRoute(List<GroceryItemEntity> items) {
        List<GroceryItemEntity> sorted = items != null ? new ArrayList<>(items) : new ArrayList<>();
        sorted.sort((a, b) -> {
            if (a == null && b == null) return 0;
            if (a == null) return 1;
            if (b == null) return -1;
            int orderA = getAisleOrderPriority(classifyAisleCategory(a.getName()));
            int orderB = getAisleOrderPriority(classifyAisleCategory(b.getName()));
            return Integer.compare(orderA, orderB);
        });
        return sorted;
    }

    private static int aislePriority(String category, List<String> aisleOrder) {
        if (aisleOrder != null && !aisleOrder.isEmpty()) {
            int index = aisleOrder.indexOf(category);
            if (index >= 0) return index;
            return aisleOrder.size() + getAisleOrderPriority(category);
        }
        return getAisleOrderPriority(category);
    }

    private static int getAisleOrderPriority(String category) {
        switch (category) {
            case "Produce": return 1;
            case "Dairy": return 2;
            case "Spices": return 3;
            case "Grains & Pulses": return 4;
            default: return 5;
        }
    }

    /**
     * Sorts grocery items dynamically according to custom store aisle walk order.
     */
    public static List<GroceryItemEntity> sortItemsByCustomAisleOrder(
            List<GroceryItemEntity> items, List<String> customAisleSequence) {
        if (items == null || items.isEmpty()) return new ArrayList<>();
        if (customAisleSequence == null || customAisleSequence.isEmpty()) {
            return sortItemsByAisleRoute(items);
        }
        return sortGroceryItems(items, SORT_CATEGORY, customAisleSequence);
    }

    /**
     * Formats unpurchased grocery list items into a clean text checklist for sharing.
     */
    public static String formatBatchGroceryShareText(List<GroceryItemEntity> items) {
        StringBuilder sb = new StringBuilder("*Shopping List*\n\n");
        if (items != null) {
            for (GroceryItemEntity item : items) {
                if (item != null && !item.isPurchased() && item.getName() != null) {
                    sb.append("[ ] ").append(item.getName().trim()).append("\n");
                }
            }
        }
        return sb.toString().trim();
    }

    /** Classification of a deduplicated weekly meal-plan ingredient before insertion. */
    public enum WeekCandidateStatus {
        NEW,
        UNCERTAIN_PANTRY,
        IN_PANTRY,
        ON_LIST
    }

    /** One deduplicated weekly meal-plan ingredient ready for preview/selection. */
    public static final class WeekGroceryCandidate {
        public final String name;
        public final String source;
        public final WeekCandidateStatus status;
        public final String matchedDetail;
        public final int mergedOccurrenceCount;
        public final boolean defaultChecked;

        public WeekGroceryCandidate(
                String name,
                String source,
                WeekCandidateStatus status,
                String matchedDetail,
                int mergedOccurrenceCount,
                boolean defaultChecked) {
            this.name = name;
            this.source = source;
            this.status = status;
            this.matchedDetail = matchedDetail;
            this.mergedOccurrenceCount = mergedOccurrenceCount;
            this.defaultChecked = defaultChecked;
        }
    }

    /**
     * Deduplicates and merges quantities across {@code rawWeekItems}, then
     * classifies each candidate against {@code existingGroceryItems} and
     * {@code availablePantryItems}. Ordered for review: missing items first,
     * then uncertain pantry matches (both pre-checked), followed by exact pantry
     * matches and items already on the grocery list (unchecked by default).
     */
    public static List<WeekGroceryCandidate> prepareWeekGroceryCandidates(
            List<GroceryItemEntity> rawWeekItems,
            List<GroceryItemEntity> existingGroceryItems,
            List<PantryItemEntity> availablePantryItems) {
        if (rawWeekItems == null || rawWeekItems.isEmpty()) {
            return new ArrayList<>();
        }

        Map<String, Integer> occurrenceCounts = new HashMap<>();
        for (GroceryItemEntity raw : rawWeekItems) {
            if (raw == null || raw.getName() == null || raw.getName().trim().isEmpty()) {
                continue;
            }
            String key = GroceryMergeAndAisleHelper.parseGroceryName(raw.getName()).key;
            if (!key.isEmpty()) {
                occurrenceCounts.put(key, occurrenceCounts.getOrDefault(key, 0) + 1);
            }
        }

        GroceryMergeAndAisleHelper.MergePlan weekPlan =
                GroceryMergeAndAisleHelper.planMerge(null, rawWeekItems);

        List<WeekGroceryCandidate> newItems = new ArrayList<>();
        List<WeekGroceryCandidate> uncertainPantryItems = new ArrayList<>();
        List<WeekGroceryCandidate> inPantryItems = new ArrayList<>();
        List<WeekGroceryCandidate> onListItems = new ArrayList<>();

        for (GroceryItemEntity item : weekPlan.toInsert) {
            if (item == null || item.getName() == null || item.getName().trim().isEmpty()) {
                continue;
            }
            String name = item.getName().trim();
            String key = GroceryMergeAndAisleHelper.parseGroceryName(name).key;
            int occurrences = key.isEmpty() ? 1 : Math.max(1, occurrenceCounts.getOrDefault(key, 1));

            GroceryMergeAndAisleHelper.MergePlan listPlan = GroceryMergeAndAisleHelper.planMerge(
                    existingGroceryItems, Collections.singletonList(item));
            if (listPlan.mergedCount > 0 && !listPlan.toUpdate.isEmpty()) {
                onListItems.add(new WeekGroceryCandidate(
                        name,
                        item.getSource(),
                        WeekCandidateStatus.ON_LIST,
                        listPlan.toUpdate.get(0).getName(),
                        occurrences,
                        false));
                continue;
            }
            if (listPlan.duplicateCount > 0) {
                onListItems.add(new WeekGroceryCandidate(
                        name,
                        item.getSource(),
                        WeekCandidateStatus.ON_LIST,
                        null,
                        occurrences,
                        false));
                continue;
            }

            String exactPantryMatch = null;
            String uncertainPantryMatch = null;
            if (availablePantryItems != null) {
                for (PantryItemEntity pantry : availablePantryItems) {
                    if (pantry == null || pantry.getName() == null) continue;
                    RecipeScalerUtil.PantryMatchKind kind =
                            RecipeScalerUtil.classifyPantryMatch(name, pantry.getName());
                    if (kind == RecipeScalerUtil.PantryMatchKind.EXACT) {
                        exactPantryMatch = pantry.getName().trim();
                        break;
                    } else if (kind == RecipeScalerUtil.PantryMatchKind.UNCERTAIN
                            && uncertainPantryMatch == null) {
                        uncertainPantryMatch = pantry.getName().trim();
                    }
                }
            }

            if (exactPantryMatch != null) {
                inPantryItems.add(new WeekGroceryCandidate(
                        name,
                        item.getSource(),
                        WeekCandidateStatus.IN_PANTRY,
                        exactPantryMatch,
                        occurrences,
                        false));
            } else if (uncertainPantryMatch != null) {
                uncertainPantryItems.add(new WeekGroceryCandidate(
                        name,
                        item.getSource(),
                        WeekCandidateStatus.UNCERTAIN_PANTRY,
                        uncertainPantryMatch,
                        occurrences,
                        true));
            } else {
                newItems.add(new WeekGroceryCandidate(
                        name,
                        item.getSource(),
                        WeekCandidateStatus.NEW,
                        null,
                        occurrences,
                        true));
            }
        }

        List<WeekGroceryCandidate> ordered = new ArrayList<>(weekPlan.toInsert.size());
        ordered.addAll(newItems);
        ordered.addAll(uncertainPantryItems);
        ordered.addAll(inPantryItems);
        ordered.addAll(onListItems);
        return ordered;
    }
}
