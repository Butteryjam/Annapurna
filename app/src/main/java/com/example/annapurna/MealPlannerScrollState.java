// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

/** In-memory, per-day scroll positions with an explicit pending-restore state. */
final class MealPlannerScrollState {

    private final String[] days;
    private final int[] positions;
    private String restoredDay;

    MealPlannerScrollState(String[] days) {
        this.days = days.clone();
        positions = new int[days.length];
    }

    void remember(String day, int scrollY) {
        // Do not save the previous day's viewport during an asynchronous day switch.
        int index = indexOf(day);
        if (index >= 0 && day.equals(restoredDay)) {
            positions[index] = Math.max(0, scrollY);
        }
    }

    void beginRestore() {
        restoredDay = null;
    }

    boolean needsRestore(String day) {
        return !day.equals(restoredDay);
    }

    int positionFor(String day) {
        int index = indexOf(day);
        return index < 0 ? 0 : positions[index];
    }

    void markRestored(String day) {
        restoredDay = day;
    }

    int[] snapshot() {
        return positions.clone();
    }

    void restorePositions(int[] saved) {
        if (saved == null || saved.length != positions.length) return;
        for (int i = 0; i < saved.length; i++) {
            positions[i] = Math.max(0, saved[i]);
        }
        beginRestore();
    }

    private int indexOf(String day) {
        for (int i = 0; i < days.length; i++) {
            if (days[i].equals(day)) return i;
        }
        return -1;
    }
}
