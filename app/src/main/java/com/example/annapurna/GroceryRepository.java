// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.Collections;
import java.util.List;

/**
 * Single entry point for adding grocery items, so every add path (manual,
 * quick staples, recipe detail, meal planner, pantry suggestions, voice)
 * deduplicates and merges quantities the same way. Undo, backup restore,
 * and import intentionally bypass this and reinsert exact rows through the
 * DAO. Callers must invoke it off the main thread.
 */
public final class GroceryRepository {

    // Serializes read plan write across the several executors that add
    // grocery items, so two quick adds cannot both miss each other.
    private static final Object ADD_LOCK = new Object();

    private final GroceryDao groceryDao;

    public GroceryRepository(GroceryDao groceryDao) {
        this.groceryDao = groceryDao;
    }

    public GroceryRepository(AppDatabase database) {
        this(database.groceryDao());
    }

    /** Counts from one merged add, for caller toasts and dialogs. */
    public static final class AddResult {
        public final int addedCount;
        public final int mergedCount;
        public final int duplicateCount;

        AddResult(int addedCount, int mergedCount, int duplicateCount) {
            this.addedCount = addedCount;
            this.mergedCount = mergedCount;
            this.duplicateCount = duplicateCount;
        }

        /** Rows that changed the list, newly added or quantity merged. */
        public int changedCount() {
            return addedCount + mergedCount;
        }
    }

    public AddResult addOrMerge(String name, String source) {
        if (name == null || name.trim().isEmpty()) {
            return new AddResult(0, 0, 0);
        }
        return addOrMerge(Collections.singletonList(
                new GroceryItemEntity(name.trim(), source)));
    }

    public AddResult addOrMerge(List<GroceryItemEntity> incoming) {
        synchronized (ADD_LOCK) {
            GroceryMergeAndAisleHelper.MergePlan plan = GroceryMergeAndAisleHelper.planMerge(
                    groceryDao.getAllGroceryItemsList(), incoming);
            for (GroceryItemEntity update : plan.toUpdate) {
                groceryDao.updateGroceryItem(update);
            }
            if (!plan.toInsert.isEmpty()) {
                groceryDao.insertGroceryItems(plan.toInsert);
            }
            return new AddResult(plan.addedCount, plan.mergedCount, plan.duplicateCount);
        }
    }
}
